// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.celular;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Um jogo de mentira com o controle por IP, para experimentar a página num navegador de verdade (scripts/pagina). Ordens, uma por linha: desenho N, estado, sim, reinicia N, fim */
public final class Bancada {
    private static final Map<String, byte[]> chaves = new HashMap<>();
    private static volatile String perguntou;
    private static Celulares jogo; private static Navegador n;
    private static void liga(int desenho, File f) throws Exception {
        Celulares.Dono d = new Celulares.Dono() {
            @Override public byte[] chave(String q) { return chaves.get(q); }
            @Override public void guarda(String q, String nome, byte[] c) { chaves.put(q, c); }
            @Override public void pergunta(String q, String nome, String codigo) { perguntou = q; System.out.println("pergunta " + codigo + " " + nome); }
            @Override public void mudou() {}
        };
        jogo = new Celulares(2, "Tab S9", "Jogo de teste", desenho, d);
        n = new Navegador(jogo, d, "Tab S9", "Jogo de teste", desenho, "abc123", Navegador.class.getResourceAsStream("pagina.html").readAllBytes(), Certificado.contexto(f), () -> {});
        for (int i = 0; ; i++) try { n.liga(); break; } catch (java.net.BindException e) { if (i > 20) throw e; Thread.sleep(200); }
    }
    public static void main(String[] a) throws Exception {
        File f = new File(a[0]);
        liga(0, f); System.out.println("pronto");
        Thread t = new Thread(() -> { while (true) { jogo.cuida(System.nanoTime(), (q, p) -> n.entrega(q, p)); try { Thread.sleep(500); } catch (InterruptedException e) { return; } } });
        t.setDaemon(true); t.start();
        BufferedReader r = new BufferedReader(new InputStreamReader(System.in));
        for (String s; (s = r.readLine()) != null; ) {
            String[] q = s.split(" ");
            switch (q[0]) {
                case "desenho": jogo.desenho(Integer.parseInt(q[1])); n.desenho(Integer.parseInt(q[1])); System.out.println("certo"); break;
                case "sim": jogo.responde(perguntou, true); System.out.println("certo"); break;
                case "reinicia": jogo.tchau((x, p) -> n.entrega(x, p)); n.close(); Thread.sleep(1500); liga(Integer.parseInt(q[1]), f); System.out.println("certo"); break;
                case "estado": {
                    int k = jogo.ligado(0) || !jogo.ligado(1) ? 0 : 1;   // o lugar de quem saiu espera por ele
                    float[] m = new float[6]; jogo.sensores(k, System.nanoTime(), m);
                    System.out.println(String.format(Locale.ROOT, "{\"ligado\":%b,\"nome\":%s,\"b\":%d,\"x\":%.3f,\"y\":%.3f,\"x2\":%.3f,\"y2\":%.3f,\"m\":[%.3f,%.3f,%.3f,%.3f,%.3f,%.3f]}", jogo.ligado(k), Navegador.aspas(jogo.nome(k)), jogo.botoes(k), jogo.x(k), jogo.y(k), jogo.x2(k), jogo.y2(k), m[0], m[1], m[2], m[3], m[4], m[5]));
                    break;
                }
                default: n.close(); return;
            }
        }
    }
}
