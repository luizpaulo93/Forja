// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.celular;

/**
 * A posição em que a pessoa estava quando entrou no controle. O jogo mede a gravidade, e cada esporte conta com o controle de um jeito: para a frente no ping-pong, para baixo no
 * golfe, para cima no boliche. Por isso a posição registrada não vira sempre "para a frente": ela vira a mais próxima das três, exata, e o resto do movimento sai dela. Para a
 * frente, o lado do celular que estiver para cima passa a ser o dos botões, como se um Wii Remote estivesse na mão do mesmo jeito. É um giro só, igual para a força e para o
 * giroscópio, e não muda até a pessoa sair.
 */
public final class Posicao {
    public static final int FRENTE = 1, BAIXO = 2, CIMA = 3;
    public final int qual;
    private final double[][] r;

    private Posicao(int qual, double[][] r) { this.qual = qual; this.r = r; }

    /** f: a força medida com o celular parado, nos eixos do Android. null se ela não mostra a gravidade */
    public static Posicao de(float[] f) {
        double n = Math.sqrt(f[0] * f[0] + f[1] * f[1] + f[2] * f[2]);
        if (!(n > 0.6 * NaMao.G && n < 1.4 * NaMao.G)) return null;
        double x = f[0] / n, y = f[1] / n, z = f[2] / n;
        if (Math.abs(y) > Math.sqrt(0.5)) {   // em pé, o topo para cima ou para baixo: o menor giro que o deixa a prumo
            double s = Math.signum(y), c = Math.abs(y), k = 1 / (1 + c);
            // leva (x, y, z) a (0, s, 0), em torno do eixo entre os dois
            double ax = -z * s, az = x * s;
            return new Posicao(y > 0 ? CIMA : BAIXO, new double[][] {{c + ax * ax * k, -az, ax * az * k}, {az, c, -ax}, {ax * az * k, ax, c + az * az * k}});
        }
        double h = Math.sqrt(x * x + z * z), c = z / h, s = x / h;   // deitado: primeiro em torno do comprimento, depois o topo no nível
        return new Posicao(FRENTE, new double[][] {{c, 0, -s}, {-y * s, h, -y * c}, {h * s, y, h * c}});
    }

    /** v: três valores nos eixos do celular, a partir de i; ficam nos do controle */
    public void gira(float[] v, int i) {
        double a = v[i], b = v[i + 1], c = v[i + 2];
        for (int k = 0; k < 3; k++) v[i + k] = (float) (r[k][0] * a + r[k][1] * b + r[k][2] * c);
    }

    /** Para onde fica o alto, visto do controle na posição registrada */
    static double[] alto(int qual) { return qual == BAIXO ? new double[] {0, -1, 0} : qual == CIMA ? new double[] {0, 1, 0} : new double[] {0, 0, 1}; }
}
