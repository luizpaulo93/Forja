// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.movimento;

/**
 * Transforma os pontos do corpo no que o acelerômetro de um Wii Remote marcaria se estivesse naquela mão. A câmera dá a posição da mão umas 30 vezes por segundo, com
 * tremor; um filtro de Kalman por eixo (posição, velocidade e aceleração) tira dela a aceleração, com pouco atraso. A direção do controle sai do antebraço e dos
 * dedos: ele aponta para onde a mão aponta, com os botões para o lado do polegar.
 *
 * Eixos do mundo, vistos pela câmera: x para a direita da imagem, y para cima, z na direção da câmera. O resultado sai como o KPAD do Wii U entrega aos jogos: x para a
 * esquerda do controle, y para fora dos botões, z para a frente, em g, com a gravidade negativa (parado e deitado na mesa, 0, -1, 0). O giro sai da mudança de direção
 * do controle entre duas leituras, como o giroscópio do Wii MotionPlus e do Joy-Con: somado, ele dá sempre a direção que a câmera viu.
 */
public final class MaoEmControle {
    private static final int OMBRO_E = 11, COTOVELO_E = 13, PULSO_E = 15, MINDINHO_E = 17, INDICADOR_E = 19, QUADRIL_E = 23;   // os da direita são estes mais um
    static final float G = 9.80665f, MAXIMO = 3.6f, GIRO_MAXIMO = 34;   // os sensores de verdade também param por aí: o acelerômetro do Wii Remote, em g, e o giroscópio, em rad/s

    private final int lado;   // 0, mão esquerda da pessoa; 1, direita
    private final Eixo[] eixos = {new Eixo(FORCA, TREMOR), new Eixo(FORCA, TREMOR), new Eixo(FORCA, TREMOR_FUNDO)};
    static double FORCA = 9e4, TREMOR = 0.012, TREMOR_FUNDO = 0.03;
    private float escala;   // metros por pixel, na distância em que a pessoa está
    private final float[] frente = {0, 0, 1}, cima = {0, 1, 0};
    private long antes = Long.MIN_VALUE;
    private boolean comDirecao;
    private final float[] antesFrente = {0, 0, 1}, antesCima = {0, 1, 0};
    /** Aceleração em g e giro em rad/s, nos eixos do controle: esquerda, para fora dos botões, frente */
    private final float[] alvo = {0, -1, 0, 0, 0, 0}, saida = {0, -1, 0, 0, 0, 0};
    private long ultimaSaida = Long.MIN_VALUE;
    /** Quanto o controle está girado em volta da linha para onde aponta, em rad: positivo para a direita, 0 com os botões para cima */
    private double rola, rolaSaida, rolaRapidez;

    public MaoEmControle(boolean direita) { lado = direita ? 1 : 0; }

    /** A mão está na imagem e dá para confiar nela */
    public static boolean ve(AchaCorpo.Corpo c, boolean direita) {
        int l = direita ? 1 : 0;
        return c.certeza[PULSO_E + l] > 0.4f && c.certeza[COTOVELO_E + l] > 0.3f && c.x[PULSO_E + l] > 0 && c.x[PULSO_E + l] < c.largura && c.y[PULSO_E + l] > 0 && c.y[PULSO_E + l] < c.altura;
    }

    /** Uma leitura da câmera; nanos é a hora em que a imagem foi feita */
    public synchronized void ponto(AchaCorpo.Corpo c, long nanos) {
        if (antes != Long.MIN_VALUE && nanos <= antes) return;
        double dt = antes == Long.MIN_VALUE ? 0 : (nanos - antes) / 1e9;
        if (dt > 0.25) { recomeca(); dt = 0; }
        antes = nanos;
        float e = escala(c);
        if (!(e > 0)) return;
        escala = escala == 0 ? e : escala + (e - escala) * (float) (1 - Math.exp(-dt / 0.7));

        int p = PULSO_E + lado, i = INDICADOR_E + lado, m = MINDINHO_E + lado, t = COTOVELO_E + lado;
        // o controle fica na palma: entre o pulso e os dedos. Na imagem a posição é mais firme do que nos pontos em metros, que só dão a profundidade
        eixos[0].le((0.6f * c.x[p] + 0.2f * (c.x[i] + c.x[m])) * escala, dt);
        eixos[1].le(-(0.6f * c.y[p] + 0.2f * (c.y[i] + c.y[m])) * escala, dt);
        eixos[2].le(-(0.6f * c.mz[p] + 0.2f * (c.mz[i] + c.mz[m])), dt);

        float[] f = une(ponta(c, t, p), 0.65f, new float[] {(c.mx[i] + c.mx[m]) / 2 - c.mx[p], -((c.my[i] + c.my[m]) / 2 - c.my[p]), -((c.mz[i] + c.mz[m]) / 2 - c.mz[p])}, 0.35f);
        float[] u = ponta(c, m, i);   // do mindinho para o indicador, que é o lado do polegar
        float k = comDirecao ? (float) (1 - Math.exp(-dt / 0.045)) : 1;
        boolean tinha = comDirecao;
        System.arraycopy(frente, 0, antesFrente, 0, 3); System.arraycopy(cima, 0, antesCima, 0, 3);
        if (norma(f)) { for (int a = 0; a < 3; a++) frente[a] += (f[a] - frente[a]) * k; if (!norma(frente)) System.arraycopy(f, 0, frente, 0, 3); comDirecao = true; }
        if (norma(u)) for (int a = 0; a < 3; a++) cima[a] += (u[a] - cima[a]) * k;
        endireita();
        gira(tinha ? dt : 0);
        calcula();
    }

    /** A mão sumiu da imagem: o movimento para aos poucos, e o controle fica na posição em que estava */
    public synchronized void sumiu() {
        for (Eixo e : eixos) e.freia();
        for (int a = 3; a < 6; a++) alvo[a] *= 0.6f;
        calcula();
    }
    public synchronized void recomeca() {
        for (Eixo e : eixos) e.zera();
        for (int a = 3; a < 6; a++) alvo[a] = 0;
        antes = Long.MIN_VALUE; comDirecao = false; escala = 0;
    }

    /** O acelerômetro agora, em g. Chamado bem mais vezes do que a câmera lê, e liga uma leitura à outra sem degraus */
    public synchronized void le(long nanos, float[] g) { anda(nanos); System.arraycopy(saida, 0, g, 0, 3); }

    /**
     * O mesmo, como os sensores de um aparelho Android medem: x para a direita do controle, y para a frente dele, z para fora dos botões. m recebe a aceleração em m/s²,
     * com a gravidade junto (parado, 0, 0, 9,81), e o giro em rad/s, pela regra da mão direita
     */
    public synchronized void sensores(long nanos, float[] m) {
        anda(nanos);
        m[0] = saida[0] * G; m[1] = -saida[2] * G; m[2] = -saida[1] * G;
        m[3] = -saida[3]; m[4] = saida[5]; m[5] = saida[4];
    }

    /**
     * O mesmo que sensores, com o que vem de o controle estar girado em volta da própria linha tirado e posto à parte, em m[6] (de -PI a PI, positivo para a direita).
     * Quem recebe gira tudo de volta. Serve ao motor que calcula também onde o controle aponta: a mira e a gravidade precisam contar o mesmo giro ao jogo
     */
    public synchronized void sensoresSemRolar(long nanos, float[] m) {
        sensores(nanos, m);
        float c = (float) Math.cos(rolaSaida), s = (float) Math.sin(rolaSaida), x = m[0], z = m[2];
        m[0] = c * x + s * z; m[2] = c * z - s * x;
        m[4] -= rolaRapidez;
        m[6] = (float) rolaSaida;
    }

    private void anda(long nanos) {
        double dt = ultimaSaida == Long.MIN_VALUE ? 1 : Math.max(0, (nanos - ultimaSaida) / 1e9);
        ultimaSaida = nanos;
        float k = (float) (1 - Math.exp(-dt / 0.012));
        for (int a = 0; a < 6; a++) saida[a] += (alvo[a] - saida[a]) * k;
        // segue o giro medido, sem os degraus de uma leitura da câmera para a outra, e volta aos poucos para o ângulo que ela viu
        double d = saida[5] * Math.min(dt, 0.1) + volta(rola - rolaSaida) * (1 - Math.exp(-dt / 0.08)), mais = 20 * dt;   // mais rápido do que isso é a conta que pulou, e não a mão
        d = Math.max(-mais, Math.min(mais, d));
        rolaSaida = volta(rolaSaida + d);
        rolaRapidez = dt > 0 && dt < 0.1 ? d / dt : 0;
    }

    /** O giro que leva a direção da leitura passada à de agora, no tempo entre as duas */
    private void gira(double dt) {
        if (!(dt > 0)) { alvo[3] = alvo[4] = alvo[5] = 0; return; }
        float[] e0 = vetorial(antesCima, antesFrente), e1 = vetorial(cima, frente), a = vetorial(e0, e1), b = vetorial(antesCima, cima), c = vetorial(antesFrente, frente);
        float[] w = {(a[0] + b[0] + c[0]) / 2, (a[1] + b[1] + c[1]) / 2, (a[2] + b[2] + c[2]) / 2};   // o eixo, com o seno do ângulo como tamanho
        double sen = Math.sqrt(escalar(w, w)), cos = (escalar(e0, e1) + escalar(antesCima, cima) + escalar(antesFrente, frente) - 1) / 2;
        double f = sen < 1e-6 ? 0 : Math.atan2(sen, cos) / sen / dt;
        float[][] eixo = {e1, cima, frente};
        for (int i = 0; i < 3; i++) { double g = escalar(w, eixo[i]) * f; alvo[3 + i] = (float) Math.max(-GIRO_MAXIMO, Math.min(GIRO_MAXIMO, g)); }
    }

    private void calcula() {
        float[] forca = {(float) eixos[0].a, (float) eixos[1].a + G, (float) eixos[2].a}, esquerda = vetorial(cima, frente);
        alvo[0] = limita(-escalar(forca, esquerda) / G);
        alvo[1] = limita(-escalar(forca, cima) / G);
        alvo[2] = limita(-escalar(forca, frente) / G);
        // com o controle quase a prumo não há lado para onde estar girado: fica o de antes
        if (Math.hypot(esquerda[1], cima[1]) > 0.3) rola = Math.atan2(esquerda[1], cima[1]);
    }

    private void endireita() {
        float d = escalar(cima, frente);
        for (int a = 0; a < 3; a++) cima[a] -= d * frente[a];
        if (norma(cima)) return;
        // o polegar ficou na linha do braço: qualquer lado serve, o mais para cima possível
        float s = Math.abs(frente[1]) < 0.9f ? 1 : 0;
        cima[0] = 0; cima[1] = s; cima[2] = 1 - s;
        d = escalar(cima, frente);
        for (int a = 0; a < 3; a++) cima[a] -= d * frente[a];
        norma(cima);
    }

    /** O tronco aparece nas duas medidas, em pixels e em metros: a razão diz quanto vale um pixel */
    private static float escala(AchaCorpo.Corpo c) {
        int[] t = {OMBRO_E, OMBRO_E + 1, QUADRIL_E, QUADRIL_E + 1};
        float px = 0, py = 0, mx = 0, my = 0;
        for (int i : t) { px += c.x[i] / 4; py += c.y[i] / 4; mx += c.mx[i] / 4; my += c.my[i] / 4; }
        double p = 0, m = 0;
        for (int i : t) { p += Math.pow(c.x[i] - px, 2) + Math.pow(c.y[i] - py, 2); m += Math.pow(c.mx[i] - mx, 2) + Math.pow(c.my[i] - my, 2); }
        return p < 100 || m < 1e-4 ? 0 : (float) Math.sqrt(m / p);
    }

    private static float[] ponta(AchaCorpo.Corpo c, int de, int ate) { return new float[] {c.mx[ate] - c.mx[de], -(c.my[ate] - c.my[de]), -(c.mz[ate] - c.mz[de])}; }
    private static float[] une(float[] a, float pa, float[] b, float pb) { norma(a); norma(b); return new float[] {a[0] * pa + b[0] * pb, a[1] * pa + b[1] * pb, a[2] * pa + b[2] * pb}; }
    private static double volta(double a) { return a > Math.PI ? a - 2 * Math.PI : a < -Math.PI ? a + 2 * Math.PI : a; }
    private static float limita(float x) { return x > MAXIMO ? MAXIMO : x < -MAXIMO ? -MAXIMO : x; }
    private static float escalar(float[] a, float[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
    private static float[] vetorial(float[] a, float[] b) { return new float[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }
    private static boolean norma(float[] v) {
        float n = (float) Math.sqrt(escalar(v, v));
        if (!(n > 1e-4f)) return false;
        for (int a = 0; a < 3; a++) v[a] /= n;
        return true;
    }

    /** Kalman de aceleração quase constante num eixo */
    static final class Eixo {
        final double q, r;
        double p, v, a;
        private final double[][] c = new double[3][3];
        private boolean vazio = true;
        Eixo(double forca, double tremor) { q = forca; r = tremor * tremor; }
        void zera() { vazio = true; v = a = 0; }
        void freia() { a *= 0.6; v *= 0.6; }

        void le(double z, double t) {
            if (vazio || t <= 0) {
                vazio = false; p = z; v = a = 0;
                for (double[] l : c) java.util.Arrays.fill(l, 0);
                c[0][0] = r; c[1][1] = 1; c[2][2] = 100;
                return;
            }
            double t2 = t * t / 2;
            p += v * t + a * t2; v += a * t;
            double[][] f = {{1, t, t2}, {0, 1, t}, {0, 0, 1}}, x = new double[3][3], n = new double[3][3];
            for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) for (int k = 0; k < 3; k++) x[i][j] += f[i][k] * c[k][j];
            for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) for (int k = 0; k < 3; k++) n[i][j] += x[i][k] * f[j][k];
            double[] g = {t * t * t / 6, t * t / 2, t};   // um tranco ao acaso durante o intervalo
            for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) n[i][j] += q * g[i] * g[j];
            double s = n[0][0] + r, e = z - p;
            double[] w = {n[0][0] / s, n[1][0] / s, n[2][0] / s};
            p += w[0] * e; v += w[1] * e; a += w[2] * e;
            for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) c[i][j] = n[i][j] - w[i] * n[0][j];
        }
    }
}
