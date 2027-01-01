// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.celular;

/**
 * Como o celular está na mão num jogo de dança. Com o braço solto, um Wii Remote ou um Joy-Con aponta para a frente com os botões para cima; um celular, mais largo, fica com as
 * costas na palma: também deitado e para a frente, mas de lado, com a tela para a perna. A força é a mesma, e cai em outro eixo. Aqui ela gira um quarto de volta em torno do
 * comprimento do celular, e o jogo recebe o que receberia do controle dele na mesma mão. Apontando para a tela, como nos menus, nada gira.
 * Um por jogador, sempre chamado da mesma linha.
 */
public final class Pegada {
    private static final double G = NaMao.G, PASSA = 0.15;
    /** O lado do celular que fica para cima: 1, o direito, na mão direita; -1, o esquerdo, na mão esquerda; 0, a tela */
    private int lado, antesDeApontar;
    private double vale;   // o giro de agora, em quartos de volta; vai de um ao outro aos poucos
    private double deLado, aponta, outroLado;   // há quantos segundos cada coisa se vê
    private double x, y, z = G;   // a gravidade, sem os trancos
    private long antes = Long.MIN_VALUE, agitou = Long.MIN_VALUE, apontou;

    public int lado() { return lado; }

    /**
     * m: a força em m/s² e o giro em rad/s, como em Celulares.sensores; p: os pontos da barra, ou null onde não há ponteiro. Os dois mudam aqui. Verdadeiro na hora em que a
     * pessoa volta a apontar: depois de uma dança inteira, o giro somado já não sabe onde a tela está (Celulares.alinha)
     */
    public boolean arruma(long nanos, float[] m, float[] p) {
        double dt = antes == Long.MIN_VALUE ? 0 : Math.max(0, Math.min(0.1, (nanos - antes) / 1e9));
        antes = nanos;
        double k = 1 - Math.exp(-dt / 0.25);
        x += (m[0] - x) * k; y += (m[1] - y) * k; z += (m[2] - z) * k;
        double forca = Math.sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]), giro = Math.sqrt(m[3] * m[3] + m[4] * m[4] + m[5] * m[5]);
        if (Math.abs(forca - G) > 0.7 * G || giro > 6) {
            agitou = nanos;
            if (lado == 0 && antesDeApontar != 0 && nanos - apontou < 4_000_000_000L) { lado = antesDeApontar; antesDeApontar = 0; }   // era só uma pose com a tela para cima: a dança segue
        }
        // parado o bastante para a força mostrar só a gravidade
        boolean calmo = Math.abs(forca - G) < 0.25 * G && giro < 2.5;
        int s = x > 0 ? 1 : -1;
        boolean lateral = calmo && Math.abs(x) > 0.75 * G;
        deLado = lateral && lado == 0 ? deLado + dt : 0;
        // uma pose com a mão virada não é a outra mão: para trocar de lado, precisa durar
        outroLado = lateral && lado != 0 && s != lado ? outroLado + dt : 0;
        // só aponta quem não está no meio de uma dança
        boolean quieto = agitou == Long.MIN_VALUE || nanos - agitou > 1_500_000_000L;
        aponta = lado != 0 && quieto && calmo && z > 0.75 * G ? aponta + dt : 0;
        boolean voltou = aponta > 0.35;
        if (deLado > 0.4 || outroLado > 3) { lado = s; deLado = outroLado = 0; } else if (voltou) { antesDeApontar = lado; apontou = nanos; lado = 0; aponta = 0; }

        vale = lado > vale ? Math.min(lado, vale + dt / PASSA) : Math.max(lado, vale - dt / PASSA);
        if (vale == 0) return voltou;
        double a = vale * Math.PI / 2; float c = (float) Math.cos(a), n = (float) Math.sin(a);
        for (int i = 0; i < 6; i += 3) { float mx = m[i], mz = m[i + 2]; m[i] = c * mx - n * mz; m[i + 2] = c * mz + n * mx; }
        if (p != null) java.util.Arrays.fill(p, 0);   // os pontos são do celular com a tela para cima: girados, o jogo os largaria
        return voltou;
    }
}
