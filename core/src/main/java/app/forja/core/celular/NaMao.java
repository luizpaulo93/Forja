// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.celular;

/**
 * Um celular na mão, no lugar do controle: em pé na palma, com o topo apontado para a TV e a tela para cima, como um Wii Remote. Os eixos dos sensores do Android são os
 * mesmos do controle nessa posição, então a força e o giro passam direto. Aqui o que falta é o tempo e a mira. O Wi-Fi entrega aos trancos: as medidas entram numa fila e
 * saem no ritmo em que foram feitas, com um atraso pequeno que se ajusta à rede. A mira sai do giro somado, com a gravidade segurando a altura.
 */
public final class NaMao {
    static final float G = 9.80665f;
    /** Medidas guardadas: mais de um segundo, a 200 por segundo */
    private static final int FILA = 256;
    /** O menor e o maior atraso que a fila põe, em ns, e até quando a última medida vale se a rede parar */
    static final long MENOR = 4_000_000, MAIOR = 45_000_000, VALE = 120_000_000;

    private final long[] quando = new long[FILA];
    private final float[][] medida = new float[FILA][6];
    private long tem;
    /** A menor diferença vista entre o relógio daqui e o do celular: a de um pacote que não esperou nada */
    private long relogio;
    private boolean comRelogio;
    private double folga = 12_000_000;
    private long chegou = Long.MIN_VALUE, saiu = Long.MIN_VALUE, ate;

    private final float[] agora = {0, 0, G, 0, 0, 0};
    /** As linhas são a direita, a frente e o alto do mundo, vistos do celular */
    private final double[][] mundo = {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}};
    private double centro, altura, forade;
    private boolean comPosicao;

    /** Medidas de um pacote, da mais antiga à mais nova; t no relógio do celular, em ns. As repetidas de um pacote anterior são puladas */
    public synchronized void chega(long[] t, float[][] m, int n, long nanos) {
        for (int i = 0; i < n; i++) {
            if (tem > 0) {
                long antes = quando[(int) ((tem - 1) % FILA)];
                if (t[i] <= antes) continue;
                if (t[i] - antes > 3_000_000_000L) comRelogio = false;   // parou e voltou
            }
            soma(t[i], m[i]);
            int k = (int) (tem % FILA);
            quando[k] = t[i]; System.arraycopy(m[i], 0, medida[k], 0, 6); tem++;
        }
        if (tem == 0) return;
        long d = nanos - quando[(int) ((tem - 1) % FILA)];
        if (!comRelogio || Math.abs(d - relogio) > 5_000_000_000L) { relogio = d; comRelogio = true; ate = Long.MIN_VALUE; }
        // os relógios andam em ritmos um pouco diferentes: a menor diferença sobe devagar, para seguir
        else if (d < relogio) relogio = d; else relogio += Math.min(d - relogio, chegou == Long.MIN_VALUE ? 0 : (nanos - chegou) / 5000);
        double tarde = d - relogio + 2_000_000, dt = chegou == Long.MIN_VALUE ? 0 : (nanos - chegou) / 1e9;
        // sobe na hora em que um pacote atrasa, e desce aos poucos
        folga = Math.max(MENOR, Math.min(MAIOR, tarde > folga ? folga + (tarde - folga) * 0.5 : folga - folga * Math.min(1, dt / 4)));
        chegou = nanos;
    }

    /** O celular está mandando */
    public synchronized boolean vivo(long nanos) { return chegou != Long.MIN_VALUE && nanos - chegou < 1_000_000_000L; }
    /** Quanto a fila atrasa agora, em ms, sem contar a rede */
    public synchronized float folgaMs() { return (float) (folga / 1e6); }
    public synchronized void recomeca() { tem = 0; comRelogio = false; comPosicao = false; chegou = saiu = Long.MIN_VALUE; folga = 12_000_000; comDireto = false; registrada = 0; comMeio = false; para(); }
    private void para() { agora[0] = agora[1] = 0; agora[2] = G; agora[3] = agora[4] = agora[5] = 0; }

    /** A posição que a pessoa registrou (Posicao), e o mundo visto do controle nela: o meio da tela fica à frente do topo do celular, esteja ele apontado para onde for */
    private int registrada;
    private final double[][] meio = new double[3][3];
    private boolean comMeio, pedeMeio;
    private long golpeou = Long.MIN_VALUE;

    /** Uma posição nova: as medidas dela já chegam giradas, e as de antes não servem */
    synchronized void registra(int qual) {
        registrada = qual; comMeio = false; pedeMeio = qual != 0;
        tem = 0; comPosicao = comDireto = false; ate = Long.MIN_VALUE;
    }
    /** O rumo de agora, com a inclinação da posição registrada: o que a mão tremeu no toque não entra */
    private void poeMeio() {
        double[] u = mundo[2], v = Posicao.alto(registrada), e = cruz(u, v);
        double c = u[0] * v[0] + u[1] * v[1] + u[2] * v[2], k = c > -0.999 ? 1 / (1 + c) : 0;
        for (int w = 0; w < 3; w++) { double[] a = mundo[w], x = cruz(e, a), y = cruz(e, x); for (int i = 0; i < 3; i++) meio[w][i] = a[i] + x[i] + y[i] * k; }
        comMeio = true; pedeMeio = false; forade = 0;
    }
    /** Os eixos do controle na posição registrada, no mundo */
    private double meio(int eixo, int w) { return meio[w][eixo]; }
    /** Gira o meio em torno do alto do mundo */
    private void viraMeio(double a) {
        double c = Math.cos(a), s = Math.sin(a);
        for (int i = 0; i < 3; i++) { double x = meio[0][i], y = meio[1][i]; meio[0][i] = c * x + s * y; meio[1][i] = c * y - s * x; }
    }
    /** O celular voltou à inclinação registrada */
    private boolean naPosicao() { double d = 0; for (int i = 0; i < 3; i++) d += mundo[2][i] * meio[2][i]; return d > 0.96; }
    /** Quanto o rumo de agora passou do meio, para a direita, só com a inclinação perto da registrada */
    private double passou() {
        double c = 0, s = 0;
        for (int i = 0; i < 3; i++) { c += mundo[0][i] * meio[0][i] + mundo[1][i] * meio[1][i]; s += mundo[0][i] * meio[1][i] - mundo[1][i] * meio[0][i]; }
        return Math.atan2(s, c);
    }

    /** O ponto da frente passa a ser o meio da tela */
    public synchronized void centraliza() {
        if (comMeio) { for (int w = 0; w < 3; w++) System.arraycopy(mundo[w], 0, meio[w], 0, 3); forade = 0; return; }
        centro = rumo(); altura = subida(); forade = 0; }

    /** Só para os lados: a altura a gravidade já segura */
    synchronized void alinha() {
        if (comMeio) { viraMeio(passou()); forade = 0; return; }
        centro = rumo(); forade = 0; }

    /** Leva tudo até o instante nanos. Os três motores leem em passos de uns 8 ms */
    private void anda(long nanos) {
        if (saiu != Long.MIN_VALUE && nanos <= saiu) return;
        double dt = saiu == Long.MIN_VALUE ? 0 : Math.min(0.1, (nanos - saiu) / 1e9);
        saiu = nanos;
        if (tem == 0 || !comRelogio) { para(); return; }
        long fim = nanos - relogio - (long) folga, ultima = quando[(int) ((tem - 1) % FILA)];
        if (fim - ultima > VALE) {   // a rede parou: o controle fica parado como estava, sem girar
            for (int i = 0; i < 3; i++) { agora[i] = (float) mundo[2][i] * G; agora[3 + i] = 0; }
            ate = fim;
            return;
        }
        // a média do que houve desde a última saída, e não uma medida só: o giro somado pelo jogo dá certo
        long de = ate == Long.MIN_VALUE || fim - ate > 60_000_000L ? fim - 4_000_000L : ate;
        if (fim > de) {
            float[] soma = new float[6], x = new float[6];
            int partes = 4;
            for (int p = 0; p < partes; p++) { em(de + (fim - de) * (2 * p + 1) / (2 * partes), x); for (int i = 0; i < 6; i++) soma[i] += x[i] / partes; }
            System.arraycopy(soma, 0, agora, 0, 6);
            ate = fim;
        }
        vira(dt);
    }

    /** A medida no instante t do celular, entre as duas vizinhas */
    private void em(long t, float[] x) {
        long i = tem - 1, primeiro = Math.max(0, tem - FILA);
        while (i > primeiro && quando[(int) (i % FILA)] > t) i--;
        float[] a = medida[(int) (i % FILA)];
        long ta = quando[(int) (i % FILA)];
        if (i == tem - 1 || t <= ta) { System.arraycopy(a, 0, x, 0, 6); return; }
        float[] b = medida[(int) ((i + 1) % FILA)];
        float k = (float) ((double) (t - ta) / (quando[(int) ((i + 1) % FILA)] - ta));
        for (int q = 0; q < 6; q++) x[q] = a[q] + (b[q] - a[q]) * k;
    }

    private void vira(double dt) {
        double[] a = {agora[0], agora[1], agora[2]}, alto = mundo[2];
        double n = Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
        if (!comPosicao) {
            if (n < 5) return;
            comPosicao = true;
            for (int i = 0; i < 3; i++) alto[i] = a[i] / n;
            // a frente do mundo é para onde o celular aponta agora
            double[] f = Math.abs(alto[1]) < 0.95 ? new double[] {0, 1, 0} : new double[] {0, 0, -Math.signum(alto[1])};
            double d = f[0] * alto[0] + f[1] * alto[1] + f[2] * alto[2];
            for (int i = 0; i < 3; i++) mundo[1][i] = f[i] - d * alto[i];
            arruma();
            if (pedeMeio) poeMeio(); else centraliza();
            return;
        }
        if (dt <= 0) return;
        double[] w = {agora[3], agora[4], agora[5]};
        // a força só mostra onde é o chão quando a mão não está acelerando
        if (Math.abs(n - G) < 1.2) {
            double[] erro = cruz(new double[] {a[0] / n, a[1] / n, a[2] / n}, alto);
            for (int i = 0; i < 3; i++) w[i] += erro[i] / 0.8;
        }
        // uma direção parada no mundo gira ao contrário vista do celular
        double r = Math.sqrt(w[0] * w[0] + w[1] * w[1] + w[2] * w[2]);
        if (r > 1e-9) {
            double[] e = {w[0] / r, w[1] / r, w[2] / r};
            double c = Math.cos(r * dt), s = -Math.sin(r * dt);
            for (double[] v : mundo) {
                double d = (e[0] * v[0] + e[1] * v[1] + e[2] * v[2]) * (1 - c);
                double[] x = cruz(e, v);
                for (int i = 0; i < 3; i++) v[i] = v[i] * c + x[i] * s + e[i] * d;
            }
            arruma();
        }
        // o giro somado foge devagar, e a pessoa se vira: se a mira fica parada fora da tela, o meio vai até ela
        double falta = comMeio ? passou() : volta(rumo() - centro), limite = Math.toRadians(14);
        forade = Math.abs(falta) > limite && r < 1 ? forade + dt : 0;
        if (comMeio) {   // a posição registrada não muda: só quando a mão está de volta nela o meio vai até onde ela aponta
            if (!naPosicao()) forade = 0;
            if (forade > 0.7) viraMeio((falta - Math.copySign(limite, falta)) * (1 - Math.exp(-dt / 0.15)));
        } else if (forade > 0.7) centro = volta(centro + (falta - Math.copySign(limite, falta)) * (1 - Math.exp(-dt / 0.15)));
    }
    private void arruma() {
        double[] d = mundo[0], f = mundo[1], u = mundo[2];
        double n = Math.sqrt(u[0] * u[0] + u[1] * u[1] + u[2] * u[2]);
        for (int i = 0; i < 3; i++) u[i] /= n;
        double p = f[0] * u[0] + f[1] * u[1] + f[2] * u[2];
        for (int i = 0; i < 3; i++) f[i] -= p * u[i];
        n = Math.sqrt(f[0] * f[0] + f[1] * f[1] + f[2] * f[2]);
        for (int i = 0; i < 3; i++) f[i] /= n;
        System.arraycopy(cruz(f, u), 0, d, 0, 3);
    }
    /** Para onde o topo do celular aponta: para a direita e para cima, em rad */
    private double rumo() { return Math.atan2(mundo[0][1], mundo[1][1]); }
    private double subida() { return Math.asin(Math.max(-1, Math.min(1, mundo[2][1]))); }
    private static double[] cruz(double[] a, double[] b) { return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }
    private static double volta(double a) { return a > Math.PI ? a - 2 * Math.PI : a < -Math.PI ? a + 2 * Math.PI : a; }

    // ---- Sem fila, para o Switch: lá o jogo soma o giro, e a mão vê qualquer espera ----

    /** Quanto a última medida vale sozinha quando a rede falha: inteira até aqui, e cada vez menos até o fim */
    private static final double SEGUE = 0.035, LARGA = 0.100;
    /** Em quanto tempo o que faltou, ou sobrou, entra no giro */
    private static final double ACERTA = 0.012;
    /** Quanto o celular já girou e quanto disso o jogo já recebeu, em rad, por eixo */
    private final double[] girou = new double[3], entregue = new double[3];
    private final float[] forte = {0, 0, G}, chao = {0, 0, G};
    private boolean novas, comDireto;
    private long direto;

    private void soma(long t, float[] m) {
        if (tem > 0) {
            int a = (int) ((tem - 1) % FILA);
            double dt = Math.min(0.25, (t - quando[a]) / 1e9), k = 1 - Math.exp(-dt / 0.2);
            for (int i = 0; i < 3; i++) { girou[i] += (medida[a][3 + i] + m[3 + i]) / 2 * dt; chao[i] += (float) ((m[i] - chao[i]) * k); }
        } else System.arraycopy(m, 0, chao, 0, 3);
        // várias medidas de uma vez: vale a mais forte, para um golpe não sumir no meio delas
        if (!novas || tranco(m) >= tranco(forte)) System.arraycopy(m, 0, forte, 0, 3);
        novas = true;
    }
    private static double tranco(float[] m) { return Math.abs(Math.sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]) - G); }

    /**
     * A força e o giro de agora, com a última medida que chegou, sem esperar por outra. Enquanto a rede falha o giro segue como estava, e quando as medidas chegam a diferença
     * entra aos poucos: o jogo recebe o giro inteiro, sem perder nem repetir
     */
    public synchronized void direto(long nanos, float[] m) {
        if (tem == 0 || !comRelogio) { m[0] = m[1] = 0; m[2] = G; m[3] = m[4] = m[5] = 0; comDireto = false; return; }
        int u = (int) ((tem - 1) % FILA);
        double velha = Math.max(0, (nanos - relogio - quando[u]) / 1e9), dt = comDireto ? (nanos - direto) / 1e9 : 0;
        double fica = velha <= SEGUE ? 1 : velha >= LARGA ? 0 : (LARGA - velha) / (LARGA - SEGUE);
        double adiante = velha <= SEGUE ? velha : SEGUE + (Math.min(velha, LARGA) - SEGUE) * (1 + fica) / 2;
        boolean pula = !comDireto || dt > 0.25;
        for (int i = 0; i < 3; i++) {
            double alvo = girou[i] + medida[u][3 + i] * adiante, falta = alvo - entregue[i];
            // depois de uma pausa longa, a mão já está noutro lugar: começa dali
            if (pula || Math.abs(falta) > 2) { entregue[i] = alvo; m[3 + i] = (float) (medida[u][3 + i] * fica); continue; }
            double w = medida[u][3 + i] * fica;
            if (dt > 0) { w += (falta - w * dt) / Math.max(dt, ACERTA); entregue[i] += w * dt; }
            m[3 + i] = (float) w;
        }
        if (velha >= LARGA) { double n = Math.sqrt(chao[0] * chao[0] + chao[1] * chao[1] + chao[2] * chao[2]); for (int i = 0; i < 3; i++) m[i] = n < 1 ? i == 2 ? G : 0 : (float) (chao[i] / n * G); }
        else System.arraycopy(forte, 0, m, 0, 3);
        novas = false; direto = nanos; comDireto = true;
    }

    public synchronized void sensores(long nanos, float[] m) { anda(nanos); System.arraycopy(agora, 0, m, 0, 6); }

    /**
     * Os dois pontos da barra de sensores como a câmera de um Wii Remote nesta posição os veria, a 2 metros da TV e com a barra embaixo dela: x e y de 0 a 1 e tamanho, duas
     * vezes. Tamanho 0: fora da vista
     */
    public synchronized void barra(long nanos, float[] p) {
        anda(nanos);
        // com o celular registrado em pé, um golpe passa longe da tela: a câmera do controle não a veria
        double golpe = Math.sqrt(agora[3] * agora[3] + agora[4] * agora[4] + agora[5] * agora[5]);
        if (comMeio && registrada != Posicao.FRENTE && (golpe > 4 || tranco(agora) > 8)) golpeou = nanos;
        boolean some = comMeio && golpeou != Long.MIN_VALUE && nanos - golpeou < 400_000_000L;
        double c = Math.cos(centro), s = Math.sin(centro);
        for (int k = 0; k < 2; k++) {
            double lado = k == 0 ? -0.1 : 0.1, frente = 2 * Math.cos(altura) + 0.1 * Math.sin(altura), alto = 2 * Math.sin(altura) - 0.1 * Math.cos(altura);
            double wx = lado * c + frente * s, wy = -lado * s + frente * c;
            if (comMeio) {   // a 2 m do topo do celular na posição registrada, com a barra embaixo da tela
                double[] q = new double[3];
                for (int w = 0; w < 3; w++) q[w] = lado * meio(0, w) + 2 * meio(1, w) - 0.1 * meio(2, w);
                wx = q[0]; wy = q[1]; alto = q[2];
            }
            double x = mundo[0][0] * wx + mundo[1][0] * wy + mundo[2][0] * alto;
            double y = mundo[0][1] * wx + mundo[1][1] * wy + mundo[2][1] * alto;
            double z = mundo[0][2] * wx + mundo[1][2] * wy + mundo[2][2] * alto;
            float h = (float) (0.5 + 1.33 * x / y), v = (float) (0.5 + 1.773 * z / y);
            boolean vista = comPosicao && !some && y > 0.1 && h >= 0 && h < 1 && v >= 0 && v < 1;
            p[k * 3] = vista ? h : 0; p[k * 3 + 1] = vista ? v : 0; p[k * 3 + 2] = vista ? 0.14f : 0;
        }
    }
}
