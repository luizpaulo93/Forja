// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.movimento;

/**
 * Transforma os pontos do corpo no que o acelerômetro de um Wii Remote marcaria se estivesse naquela mão. A câmera dá a posição da mão umas 30 vezes por segundo, com
 * tremor e atraso; um {@link Previsor} por eixo tira dela a aceleração. A direção do controle sai do antebraço e dos dedos: ele aponta para onde a mão aponta, com os botões
 * para o lado do polegar. Quem lê os sensores recebe o que se espera para aquele instante, então o movimento anda também entre uma imagem e outra.
 *
 * Eixos do mundo, vistos pela câmera: x para a direita da imagem, y para cima, z na direção da câmera. O resultado sai como o KPAD do Wii U entrega aos jogos: x para a
 * esquerda do controle, y para fora dos botões, z para a frente, em g, com a gravidade negativa (parado e deitado na mesa, 0, -1, 0). O giro é a rapidez com que
 * essa direção muda, como no giroscópio do Wii MotionPlus e do Joy-Con: somado, ele dá sempre a direção que sai daqui.
 */
public final class MaoEmControle {
    private static final int OMBRO_E = 11, COTOVELO_E = 13, PULSO_E = 15, MINDINHO_E = 17, INDICADOR_E = 19, QUADRIL_E = 23;   // os da direita são estes mais um
    static final float G = 9.80665f, MAXIMO = 3.6f, GIRO_MAXIMO = 34;   // os sensores de verdade também param por aí: o acelerômetro do Wii Remote, em g, e o giroscópio, em rad/s

    private final int lado;   // 0, mão esquerda da pessoa; 1, direita
    /**
     * Entre demorar menos e tremer menos não há como ter tudo: a força é a segunda derivada de pontos que tremem. Numa dança simulada, com 1,2 pixel de tremor e a câmera a 30 leituras por segundo
     * e 100 ms, a força chega 178 ms depois do braço na FIRME, 164 na EQUILIBRADA e 139 na RAPIDA; a 45 por segundo e 60 ms, em 131, 119 e 101. Parada, ela treme 0,011, 0,017 e 0,049 g
     */
    public enum Resposta {
        FIRME(11, 1.33, 9.6e5, 0.6, 0.5, 0.6), EQUILIBRADA(8, 0.9, 3.7e5, 1, 1, 0.8), RAPIDA(8, 0.5, 3.7e5, 1, 1, 0.8);
        final Previsor.Jeito forca, fundo;
        /** Quanto do atraso da câmera a conta adianta, na força e na direção; e, em m/s, o tamanho de um gesto que passa inteiro */
        final double adiantaForca, adianta, rapidez;
        Resposta(double ritmo, double perda, double tranco, double adiantaForca, double adianta, double rapidez) {
            forca = new Previsor.Jeito(ritmo, perda, tranco, 0.0062); fundo = new Previsor.Jeito(ritmo, perda, tranco, 0.0186);
            this.adiantaForca = adiantaForca; this.adianta = adianta; this.rapidez = rapidez;
        }
    }
    private final Resposta resposta;
    static Previsor.Jeito ANTEBRACO = new Previsor.Jeito(17, 0.5, 2e6, 0.06), POLEGAR = new Previsor.Jeito(17, 0.5, 2e6, 0.4);
    /** Mais do que LONGE segundos, ninguém adivinha */
    static double LONGE = 0.16, CALMA = 2, VOLTA = 0.1;
    /** Parada ou devagar, o que sobra na conta é o tremor dos pontos: a direção anda com calma, em VOLTA_PARADA segundos, e a força fica na gravidade. Um gesto acima destes tamanhos passa inteiro */
    static double VOLTA_PARADA = 0.4, ANGULO = 0.35, ROLA = 2;
    private final Previsor[] lugar;
    private final Previsor[] ponta = {new Previsor(ANTEBRACO), new Previsor(ANTEBRACO), new Previsor(ANTEBRACO)}, dedos = {new Previsor(POLEGAR), new Previsor(POLEGAR), new Previsor(POLEGAR)};
    private final Previsor[][] todos;
    private float escala;   // metros por pixel, na distância em que a pessoa está
    private final float[] frente = {0, 0, 1}, cima = {0, 1, 0};
    private long antes = Long.MIN_VALUE;
    private boolean comDirecao, comecou;
    /** Aceleração em g e giro em rad/s, nos eixos do controle: esquerda, para fora dos botões, frente */
    private final float[] saida = {0, -1, 0, 0, 0, 0};
    private long ultimaSaida = Long.MIN_VALUE;
    /** Quanto o controle está girado em volta da linha para onde aponta, em rad: positivo para a direita, 0 com os botões para cima */
    private double rola, rolaSaida, rolaRapidez;
    /** Quanto a mão se move, em (m/s)², contando também a força: no fim de um balanço ela para, mas o gesto não acabou */
    private double gesto;
    /** Quanto os pontos tremem aqui, com esta luz e esta distância, perto do esperado: 1 é o comum */
    private final Tremor tremeLugar = new Tremor(2, 0.0095), tremePonta = new Tremor(3, 0.14);

    /** Três leituras seguidas de uma mão lenta quase andam em linha reta: o que sai da linha é tremor. Vale o que se vê num terço das vezes, para um gesto rápido não contar */
    static final class Tremor {
        private final double[] a, b; private final double comum; private int tem; double vezes = 1;
        Tremor(int eixos, double comum) { a = new double[eixos]; b = new double[eixos]; this.comum = comum; }
        void le(double... z) {
            double q = 0;
            for (int i = 0; i < a.length; i++) { q += Math.pow(z[i] - 2 * b[i] + a[i], 2); a[i] = b[i]; b[i] = z[i]; }
            if (++tem > 2) vezes = Math.max(0.6, Math.min(3, vezes * Math.exp(Math.sqrt(q) / comum > vezes ? 0.035 : -0.0175)));
        }
        void zera() { tem = 0; }
    }

    public MaoEmControle(boolean direita) { this(direita, Resposta.FIRME); }
    public MaoEmControle(boolean direita, Resposta r) {
        lado = direita ? 1 : 0; resposta = r;
        lugar = new Previsor[] {new Previsor(r.forca), new Previsor(r.forca), new Previsor(r.fundo)};
        todos = new Previsor[][] {lugar, ponta, dedos};
    }

    /** A mão está na imagem e dá para confiar nela */
    public static boolean ve(AchaCorpo.Corpo c, boolean direita) {
        int l = direita ? 1 : 0;
        return c.certeza[PULSO_E + l] > 0.4f && c.certeza[COTOVELO_E + l] > 0.3f && c.x[PULSO_E + l] > 0 && c.x[PULSO_E + l] < c.largura && c.y[PULSO_E + l] > 0 && c.y[PULSO_E + l] < c.altura;
    }

    /** Uma leitura da câmera; nanos é a hora em que a imagem foi feita */
    public synchronized void ponto(AchaCorpo.Corpo c, long nanos) {
        if (antes != Long.MIN_VALUE && nanos <= antes) return;
        double dt = antes == Long.MIN_VALUE ? 0 : (nanos - antes) / 1e9;
        if (dt > 0.45) { recomeca(); dt = 0; }
        antes = nanos;
        float e = escala(c);
        if (!(e > 0)) return;
        escala = escala == 0 ? e : escala + (e - escala) * (float) (1 - Math.exp(-dt / 0.7));

        int p = PULSO_E + lado, i = INDICADOR_E + lado, m = MINDINHO_E + lado, t = COTOVELO_E + lado;
        // o controle fica na palma: entre o pulso e os dedos. Na imagem a posição é mais firme do que nos pontos em metros, que só dão a profundidade
        double x = (0.6f * c.x[p] + 0.2f * (c.x[i] + c.x[m])) * escala, y = -(0.6f * c.y[p] + 0.2f * (c.y[i] + c.y[m])) * escala;
        lugar[0].le(x, dt); lugar[1].le(y, dt); tremeLugar.le(x, y);
        lugar[2].le(-(0.6f * c.mz[p] + 0.2f * (c.mz[i] + c.mz[m])), dt);

        float[] f = une(ponta(c, t, p), 0.65f, new float[] {(c.mx[i] + c.mx[m]) / 2 - c.mx[p], -((c.my[i] + c.my[m]) / 2 - c.my[p]), -((c.mz[i] + c.mz[m]) / 2 - c.mz[p])}, 0.35f);
        float[] u = ponta(c, m, i);   // do mindinho para o indicador, que é o lado do polegar
        if (norma(f)) { for (int a = 0; a < 3; a++) ponta[a].le(f[a], dt); tremePonta.le(f[0], f[1], f[2]); comDirecao = true; }
        if (norma(u)) for (int a = 0; a < 3; a++) dedos[a].le(u[a], dt);
    }

    /** A mão sumiu da imagem: o movimento para aos poucos, e o controle fica na posição em que estava */
    public synchronized void sumiu() {
        for (Previsor[] l : todos) for (Previsor p : l) p.freia();
    }
    public synchronized void recomeca() {
        for (Previsor[] l : todos) for (Previsor p : l) p.zera();
        antes = Long.MIN_VALUE; escala = 0; gesto = 0; tremeLugar.zera(); tremePonta.zera();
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
        double dt = ultimaSaida == Long.MIN_VALUE ? 1 : Math.max(0, (nanos - ultimaSaida) / 1e9), idade = antes == Long.MIN_VALUE ? 0 : Math.max(0, Math.min(LONGE, (nanos - antes) / 1e9));
        ultimaSaida = nanos;
        if (dt == 0) return;
        float[] w = comDirecao ? aponta(idade * resposta.adianta, dt) : new float[3];

        double[][] passo = resposta.forca.passo(idade * resposta.adiantaForca), fundo = resposta.fundo.passo(idade * resposta.adiantaForca);
        float[] forca = {(float) lugar[0].depois(passo, 2), (float) lugar[1].depois(passo, 2), (float) lugar[2].depois(fundo, 2)}, esquerda = vetorial(cima, frente);
        double mexe = 0;
        for (int a = 0; a < 3; a++) { double peso = a < 2 ? 1 : 0.1; mexe += peso * (Math.pow(lugar[a].depois(a < 2 ? passo : fundo, 1), 2) + Math.pow(forca[a] / 11, 2)); }   // a profundidade treme três vezes mais
        gesto = Math.max(mexe, gesto * Math.exp(-dt / 0.06));
        double limiar = Math.pow(resposta.rapidez * tremeLugar.vezes, 4), vale = gesto * gesto / (gesto * gesto + limiar);
        for (int a = 0; a < 3; a++) forca[a] *= (float) vale;
        forca[1] += G;
        float[][] eixo = {esquerda, cima, frente};
        float k = (float) (1 - Math.exp(-dt / 0.012));   // uma imagem nova corrige a conta; o degrau disso não chega ao jogo
        for (int a = 0; a < 3; a++) {
            saida[a] += (limita(-escalar(forca, eixo[a]) / G) - saida[a]) * k;
            saida[3 + a] = (float) Math.max(-GIRO_MAXIMO, Math.min(GIRO_MAXIMO, escalar(w, eixo[a])));
        }

        // com o controle quase a prumo não há lado para onde estar girado: fica o de antes
        if (Math.hypot(esquerda[1], cima[1]) > 0.3) rola = Math.atan2(esquerda[1], cima[1]);
        double d = volta(rola - rolaSaida), mais = 20 * dt;   // mais rápido do que isso é a conta que pulou, e não a mão
        d = Math.max(-mais, Math.min(mais, d));
        rolaSaida = volta(rolaSaida + d);
        rolaRapidez = dt < 0.1 ? d / dt : 0;
    }

    /** Leva o controle até a direção esperada para daqui a adiante segundos da última imagem, e devolve o giro que o levou, em rad/s nos eixos do mundo */
    private float[] aponta(double adiante, double dt) {
        double[][] a = ANTEBRACO.passo(adiante), b = POLEGAR.passo(adiante);
        float[] f = new float[3], df = new float[3], u = new float[3], du = new float[3];
        for (int i = 0; i < 3; i++) { f[i] = (float) ponta[i].depois(a, 0); df[i] = (float) ponta[i].depois(a, 1); u[i] = (float) dedos[i].depois(b, 0); du[i] = (float) dedos[i].depois(b, 1); }
        float t = (float) Math.sqrt(escalar(f, f));
        if (!norma(f)) return new float[3];
        float l = escalar(f, df);
        for (int i = 0; i < 3; i++) df[i] = (df[i] - l * f[i]) / t;
        float[] w = vetorial(f, df);
        float d = escalar(u, f);
        for (int i = 0; i < 3; i++) u[i] -= d * f[i];
        float n = (float) Math.sqrt(escalar(u, u));
        if (n > 0.2f) {
            for (int i = 0; i < 3; i++) u[i] /= n;
            float[] e = vetorial(u, f);
            float g = -(escalar(e, du) - d * escalar(e, df)) / n;
            for (int i = 0; i < 3; i++) w[i] += g * f[i];
        } else {   // o polegar ficou na linha do braço: o lado continua o de antes
            System.arraycopy(cima, 0, u, 0, 3);
            endireita(u, f);
        }
        if (!comecou || dt > 0.2) { comecou = true; System.arraycopy(f, 0, frente, 0, 3); System.arraycopy(u, 0, cima, 0, 3); return new float[3]; }
        // parada, a mão não treme: só um gesto de verdade leva a velocidade prevista
        float[] falta = leva(cima, frente, u, f);
        // o giro em volta da própria linha sai dos dedos, que tremem muito mais do que o braço: vai à parte, para não soltar o resto
        float rola = escalar(w, frente), faltaRola = escalar(falta, frente);
        for (int i = 0; i < 3; i++) { w[i] -= rola * frente[i]; falta[i] -= faltaRola * frente[i]; }
        float[] v = calma(Math.sqrt(escalar(w, w)), Math.sqrt(escalar(falta, falta)), 1, dt), r = calma(Math.abs(rola), Math.abs(faltaRola), ROLA, dt);
        for (int i = 0; i < 3; i++) w[i] = w[i] * v[0] + falta[i] * v[1] + (rola * r[0] + faltaRola * r[1]) * frente[i];
        float mais = (float) Math.sqrt(escalar(w, w));
        if (mais > GIRO_MAXIMO) for (int i = 0; i < 3; i++) w[i] *= GIRO_MAXIMO / mais;
        gira(cima, w, dt); gira(frente, w, dt);
        norma(frente); endireita(cima, frente);
        return w;
    }

    /** Quanto vale da rapidez prevista, e quanto por segundo do que falta para a direção vista: pouco com a mão parada, quase tudo num gesto */
    private float[] calma(double rapidez, double falta, double maior, double dt) {
        double vezes = tremePonta.vezes * maior, quanto = rapidez / (rapidez + CALMA * vezes), longe = falta / (ANGULO * vezes),
                parada = VOLTA_PARADA * maior, volta = 1 / (1 / parada + (1 / VOLTA - 1 / parada) * Math.min(1, quanto * quanto + longe * longe));
        return new float[] {(float) quanto, (float) ((1 - Math.exp(-dt / volta)) / dt)};
    }

    /** O giro que leva uma direção à outra: o eixo, com o ângulo como tamanho */
    private static float[] leva(float[] cima0, float[] frente0, float[] cima1, float[] frente1) {
        float[] e0 = vetorial(cima0, frente0), e1 = vetorial(cima1, frente1), a = vetorial(e0, e1), b = vetorial(cima0, cima1), c = vetorial(frente0, frente1);
        float[] w = {(a[0] + b[0] + c[0]) / 2, (a[1] + b[1] + c[1]) / 2, (a[2] + b[2] + c[2]) / 2};
        double sen = Math.sqrt(escalar(w, w)), cos = (escalar(e0, e1) + escalar(cima0, cima1) + escalar(frente0, frente1) - 1) / 2;
        float f = sen < 1e-6 ? 0 : (float) (Math.atan2(sen, cos) / sen);
        for (int i = 0; i < 3; i++) w[i] *= f;
        return w;
    }
    private static void gira(float[] v, float[] w, double dt) {
        double r = Math.sqrt(escalar(w, w));
        if (r * dt < 1e-9) return;
        float[] n = {(float) (w[0] / r), (float) (w[1] / r), (float) (w[2] / r)}, x = vetorial(n, v);
        float c = (float) Math.cos(r * dt), s = (float) Math.sin(r * dt), d = escalar(n, v) * (1 - c);
        for (int i = 0; i < 3; i++) v[i] = v[i] * c + x[i] * s + n[i] * d;
    }

    private static void endireita(float[] cima, float[] frente) {
        float d = escalar(cima, frente);
        for (int a = 0; a < 3; a++) cima[a] -= d * frente[a];
        if (norma(cima)) return;
        // qualquer lado serve, o mais para cima possível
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
}
