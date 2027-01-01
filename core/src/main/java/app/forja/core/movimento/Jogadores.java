// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.movimento;

/**
 * Uma ou duas pessoas na frente da câmera, cada uma com um controle na mão. Junta o que os consoles precisam de cada uma: o movimento da mão do controle, o da outra mão
 * (o Nunchuk, ou o outro Joy-Con), para onde ela aponta, e os botões A e B feitos com o braço livre: erguido até o rosto ou mais é o A, aberto para o lado é o B.
 */
public final class Jogadores implements Fonte {
    private static final int OMBRO = 11, COTOVELO = 13, PULSO = 15, QUADRIL = 23;   // os da mão direita são estes mais um

    private static final class Um {
        boolean direita, gente, mao, a, b, aponta;
        MaoEmControle segura, livre;
        int vezesA, vezesB;
        /** Onde a mão aponta, pelo que a câmera viu; e px, py, o que o jogo recebeu por último */
        final Previsor mx = new Previsor(MIRA), my = new Previsor(MIRA);
        float px, py;
        long antes = Long.MIN_VALUE, saiu = Long.MIN_VALUE;
    }
    /** Em meias telas: um gesto largo passa de 1 */
    static Previsor.Jeito MIRA = new Previsor.Jeito(17.5, 0.9, 1.8e7, 0.067);
    static double ADIANTA = 0.55, CALMA = 1.1, VOLTA_PARADA = 0.4, VOLTA = 0.055;
    private final Um[] um;
    private final boolean gestos;

    /** direita[i]: a mão que segura o controle do jogador i. gestos: o braço livre faz o A e o B */
    public Jogadores(boolean[] direita, boolean gestos) { this(direita, gestos, MaoEmControle.Resposta.FIRME); }
    public Jogadores(boolean[] direita, boolean gestos, MaoEmControle.Resposta r) {
        this.gestos = gestos;
        um = new Um[direita.length];
        for (int i = 0; i < um.length; i++) {
            Um u = um[i] = new Um();
            u.direita = direita[i]; u.segura = new MaoEmControle(direita[i], r); u.livre = new MaoEmControle(!direita[i], r);
        }
    }

    @Override public int quantos() { return um.length; }
    public boolean direita(int j) { return um[j].direita; }
    /** A pessoa está na imagem */
    public synchronized boolean gente(int j) { return um[j].gente; }
    /** A mão do controle também, e dá para confiar nela */
    public synchronized boolean mao(int j) { return um[j].mao; }
    public synchronized boolean a(int j) { return um[j].a; }
    public synchronized boolean b(int j) { return um[j].b; }
    /**
     * Para onde a mão do controle aponta no instante nanos: x para a direita e y para cima, de -1 a 1 dentro da tela. Falso sem a mão na imagem. Chamado bem mais vezes do que a
     * câmera lê: a mira anda entre uma imagem e outra, e adianta o atraso dela. Parada, não treme
     */
    public synchronized boolean aponta(int j, long nanos, float[] p) {
        Um u = um[j];
        if (u.aponta) {
            double dt = u.saiu == Long.MIN_VALUE ? 1 : Math.max(0, (nanos - u.saiu) / 1e9), idade = Math.max(0, Math.min(MaoEmControle.LONGE, (nanos - u.antes) / 1e9));
            u.saiu = nanos;
            double[][] a = MIRA.passo(idade * ADIANTA);
            double x = u.mx.depois(a, 0), y = u.my.depois(a, 0), vx = u.mx.depois(a, 1), vy = u.my.depois(a, 1), v = Math.hypot(vx, vy), quanto = v / (v + CALMA);
            if (dt > 0.2) { u.px = (float) x; u.py = (float) y; }
            else {
                double k = 1 - Math.exp(-dt / (VOLTA_PARADA + (VOLTA - VOLTA_PARADA) * quanto));
                u.px += (float) (vx * quanto * dt + (x - u.px) * k); u.py += (float) (vy * quanto * dt + (y - u.py) * k);
            }
            u.px = Math.max(-1.3f, Math.min(1.3f, u.px)); u.py = Math.max(-1.3f, Math.min(1.3f, u.py));
        }
        p[0] = u.px; p[1] = u.py;
        return u.aponta;
    }

    @Override public void le(int j, long nanos, float[] g) { um[j].segura.le(nanos, g); }
    @Override public void sensores(int j, long nanos, float[] m) { um[j].segura.sensores(nanos, m); }
    /** m tem 7 lugares: o último é quanto o controle está girado em volta da linha para onde aponta */
    public void sensoresSemRolar(int j, long nanos, float[] m) { um[j].segura.sensoresSemRolar(nanos, m); }
    @Override public void outraMao(int j, long nanos, float[] m) { um[j].livre.sensores(nanos, m); }

    /** Uma leitura da câmera. nanos é a hora em que a imagem foi feita */
    public synchronized void leitura(AchaCorpo.Corpo[] c, boolean[] achou, long nanos) {
        for (int j = 0; j < um.length; j++) {
            Um u = um[j];
            u.gente = achou[j];
            u.mao = u.gente && MaoEmControle.ve(c[j], u.direita);
            if (u.mao) u.segura.ponto(c[j], nanos); else u.segura.sumiu();
            if (u.gente && MaoEmControle.ve(c[j], !u.direita)) u.livre.ponto(c[j], nanos); else u.livre.sumiu();
            if (gestos) gesto(u, c[j]);
            mira(u, c[j], nanos);
        }
    }

    /** O jogo parou, ou a câmera: ninguém aperta nada */
    public synchronized void sumiu() {
        for (Um u : um) { u.gente = u.mao = u.a = u.b = u.aponta = false; u.vezesA = u.vezesB = 0; u.segura.sumiu(); u.livre.sumiu(); }
    }
    public synchronized void recomeca() { sumiu(); for (Um u : um) { u.segura.recomeca(); u.livre.recomeca(); u.antes = Long.MIN_VALUE; } }
    /** Os números trocaram: o movimento de um não pode continuar no outro */
    public synchronized void troca() {
        if (um.length < 2) return;
        boolean d = um[0].direita, e = um[1].direita;   // a mão escolhida é do número, e não da pessoa
        recomeca();
        um[0].direita = d; um[1].direita = e;
    }

    private void gesto(Um u, AchaCorpo.Corpo c) {
        boolean a = false, b = false;
        int l = u.direita ? 0 : 1;   // o braço livre
        if (u.gente && c.certeza[PULSO + l] > 0.4f && c.certeza[COTOVELO + l] > 0.3f) {
            float tronco = tronco(c), alto = c.y[OMBRO + l] - c.y[PULSO + l], fora = (c.x[PULSO + l] - c.x[OMBRO + l]) * (l == 0 ? 1 : -1);   // a mão esquerda da pessoa está à direita na imagem
            // a mão na altura do rosto já basta, com o cotovelo dobrado; e o braço só meio esticado para o lado também
            a = alto > (u.a ? 0.28f : 0.4f) * tronco && fora < 0.75f * tronco;
            b = !a && fora > (u.b ? 0.42f : 0.55f) * tronco && Math.abs(alto) < (u.b ? 0.45f : 0.3f) * tronco;
        }
        // duas leituras iguais para mudar: um ponto que pula numa imagem não aperta nada
        u.vezesA = a == u.a ? 0 : u.vezesA + 1; if (u.vezesA >= 2) { u.a = a; u.vezesA = 0; }
        u.vezesB = b == u.b ? 0 : u.vezesB + 1; if (u.vezesB >= 2) { u.b = b; u.vezesB = 0; }
    }

    /** A mão na altura do peito, um pouco para fora do ombro, é o meio da tela. Meio tronco para cada lado alcança a borda */
    private void mira(Um u, AchaCorpo.Corpo c, long nanos) {
        if (!u.mao) { u.aponta = false; u.antes = Long.MIN_VALUE; return; }
        int l = u.direita ? 1 : 0;
        float t = tronco(c), fora = l == 0 ? 1 : -1;
        if (!(t > 5)) { u.aponta = false; return; }
        // a pessoa vê a tela como num espelho: a mão que vai para a direita dela vai para a esquerda da imagem
        float x = -(c.x[PULSO + l] - (c.x[OMBRO + l] + fora * 0.15f * t)) / (0.6f * t), y = -(c.y[PULSO + l] - (c.y[OMBRO + l] + 0.3f * t)) / (0.45f * t);
        x = Math.max(-1.3f, Math.min(1.3f, x)); y = Math.max(-1.3f, Math.min(1.3f, y));
        double dt = u.antes == Long.MIN_VALUE ? 0 : (nanos - u.antes) / 1e9;
        if (dt < 0) return;
        if (dt > 0.25) dt = 0;
        if (dt == 0) u.saiu = Long.MIN_VALUE;   // chegou agora: a mira nasce onde a mão está
        u.mx.le(x, dt); u.my.le(y, dt);
        u.antes = nanos; u.aponta = true;
    }

    private static float tronco(AchaCorpo.Corpo c) {
        return (float) Math.hypot((c.x[OMBRO] + c.x[OMBRO + 1] - c.x[QUADRIL] - c.x[QUADRIL + 1]) / 2, (c.y[OMBRO] + c.y[OMBRO + 1] - c.y[QUADRIL] - c.y[QUADRIL + 1]) / 2);
    }
}
