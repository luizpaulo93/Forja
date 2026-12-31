// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.movimento;

/**
 * Diz onde uma coisa que a câmera viu está agora, e não onde estava quando a imagem foi feita. Um filtro de Kalman num eixo, com posição, velocidade, aceleração e a mudança
 * dela. A aceleração de um braço não cresce para sempre: ela vai e volta umas poucas vezes por segundo, e o filtro conta com isso ({@link Jeito#ritmo}). Assim a previsão acompanha a
 * curva do gesto durante o atraso da câmera, em vez de seguir reto, e entre duas imagens o valor continua andando.
 */
final class Previsor {
    /** Como a coisa costuma se mexer: o ritmo do vai e volta em rad/s, quanto ele se perde sozinho, a força dos trancos e o tremor da medida */
    static final class Jeito {
        final double ritmo, perda, forca, tremor;
        Jeito(double ritmo, double perda, double forca, double tremor) { this.ritmo = ritmo; this.perda = perda; this.forca = forca; this.tremor = tremor; }

        /** O passo de t segundos: x depois = passo * x antes */
        double[][] passo(double t) {
            int meias = 0;
            while (t > 0.02) { t /= 2; meias++; }
            double w = ritmo * ritmo, d = 2 * perda * ritmo;
            double[][] f = {{0, t, 0, 0}, {0, 0, t, 0}, {0, 0, 0, t}, {0, 0, -w * t, -d * t}}, r = um(), k = um();
            for (int n = 1; n <= 5; n++) { k = vezes(k, f); for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) { k[i][j] /= n; r[i][j] += k[i][j]; } }
            for (; meias > 0; meias--) r = vezes(r, r);
            return r;
        }
    }

    private final Jeito jeito;
    final double[] x = new double[4];
    private double[][] c = new double[4][4];
    private boolean vazio = true;
    Previsor(Jeito j) { jeito = j; }

    void zera() { vazio = true; x[1] = x[2] = x[3] = 0; }
    /** Sem medida nova: o que se mexia vai parando */
    void freia() { for (int i = 1; i < 4; i++) x[i] *= 0.6; }

    /** Uma medida, t segundos depois da outra */
    void le(double z, double t) {
        double r = jeito.tremor * jeito.tremor;
        if (vazio || !(t > 0)) {
            vazio = false; x[0] = z; x[1] = x[2] = x[3] = 0;
            c = new double[4][4];
            double q = jeito.forca, w = jeito.ritmo, d = Math.max(0.1, jeito.perda), a = q / (4 * d * w * w * w);
            c[0][0] = r; c[1][1] = 1; c[2][2] = a; c[3][3] = a * w * w;
            return;
        }
        double[][] f = jeito.passo(t), n = vezes(vezes(f, c), vira(f));
        double[] y = new double[4];
        for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) y[i] += f[i][j] * x[j];
        int partes = 4;   // os trancos entram durante o intervalo todo, e não só no começo
        for (int k = 0; k < partes; k++) {
            double[][] g = jeito.passo(t * (k + 0.5) / partes);
            for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) n[i][j] += jeito.forca * t / partes * g[i][3] * g[j][3];
        }
        double s = n[0][0] + r, e = z - y[0];
        for (int i = 0; i < 4; i++) {
            double w = n[i][0] / s;
            x[i] = y[i] + w * e;
            for (int j = 0; j < 4; j++) c[i][j] = n[i][j] - w * n[0][j];
        }
    }

    /** O que se espera depois de um passo: a posição (0), a velocidade (1) ou a aceleração (2) */
    double depois(double[][] passo, int qual) { double r = 0; for (int j = 0; j < 4; j++) r += passo[qual][j] * x[j]; return r; }

    private static double[][] um() { double[][] r = new double[4][4]; for (int i = 0; i < 4; i++) r[i][i] = 1; return r; }
    private static double[][] vira(double[][] a) { double[][] r = new double[4][4]; for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) r[i][j] = a[j][i]; return r; }
    private static double[][] vezes(double[][] a, double[][] b) {
        double[][] r = new double[4][4];
        for (int i = 0; i < 4; i++) for (int k = 0; k < 4; k++) { double v = a[i][k]; if (v != 0) for (int j = 0; j < 4; j++) r[i][j] += v * b[k][j]; }
        return r;
    }
}
