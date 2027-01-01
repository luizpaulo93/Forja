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

    /** O alto, nos eixos do GamePad, quando ele mira reto: em pé, com o topo 30 graus para a pessoa. Medido num jogo que mira com ele (DeviceMotionHandler, no motor do Wii U) */
    private static final double[] RETO = {0, 0.8660254, -0.5};
    /** O GamePad do Wii U: a posição de agora passa a ser a que mira reto, pelo menor giro. f: nos eixos dele */
    static Posicao mira(float[] f) {
        double n = Math.sqrt(f[0] * f[0] + f[1] * f[1] + f[2] * f[2]);
        if (!(n > 0.6 * NaMao.G && n < 1.4 * NaMao.G)) return null;
        double a = f[0] / n, b = f[1] / n, d = f[2] / n, c = a * RETO[0] + b * RETO[1] + d * RETO[2];
        double x = b * RETO[2] - d * RETO[1], y = d * RETO[0] - a * RETO[2], z = a * RETO[1] - b * RETO[0], k = 1 / (1 + c);
        if (c < -0.999) return new Posicao(FRENTE, new double[][] {{1, 0, 0}, {0, -1, 0}, {0, 0, -1}});
        return new Posicao(FRENTE, new double[][] {{1 - (y * y + z * z) * k, -z + x * y * k, y + x * z * k}, {z + x * y * k, 1 - (x * x + z * z) * k, -x + y * z * k}, {-y + x * z * k, x + y * z * k, 1 - (x * x + y * y) * k}});
    }

    /** v: três valores nos eixos do celular, a partir de i; ficam nos do controle */
    public void gira(float[] v, int i) {
        double a = v[i], b = v[i + 1], c = v[i + 2];
        for (int k = 0; k < 3; k++) v[i + k] = (float) (r[k][0] * a + r[k][1] * b + r[k][2] * c);
    }

    /** Para onde fica o alto, visto do controle na posição registrada */
    static double[] alto(int qual) { return qual == BAIXO ? new double[] {0, -1, 0} : qual == CIMA ? new double[] {0, 1, 0} : new double[] {0, 0, 1}; }
}
