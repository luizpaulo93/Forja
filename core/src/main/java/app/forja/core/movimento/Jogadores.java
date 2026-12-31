// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.movimento;

/**
 * Uma ou duas pessoas na frente da câmera, cada uma com um controle na mão. Junta o que os consoles precisam de cada uma: o movimento da mão do controle, o da outra mão
 * (o Nunchuk, ou o outro Joy-Con), para onde ela aponta, e os botões A e B feitos com o braço livre: erguido acima da cabeça é o A, aberto para o lado é o B.
 */
public final class Jogadores {
    private static final int NARIZ = 0, OMBRO = 11, COTOVELO = 13, PULSO = 15, QUADRIL = 23;   // os da mão direita são estes mais um

    private static final class Um {
        boolean direita, gente, mao, a, b, aponta;
        MaoEmControle segura, livre;
        int vezesA, vezesB;
        float px, py;
        long antes = Long.MIN_VALUE;
    }
    private final Um[] um;
    private final boolean gestos;

    /** direita[i]: a mão que segura o controle do jogador i. gestos: o braço livre faz o A e o B */
    public Jogadores(boolean[] direita, boolean gestos) {
        this.gestos = gestos;
        um = new Um[direita.length];
        for (int i = 0; i < um.length; i++) {
            Um u = um[i] = new Um();
            u.direita = direita[i]; u.segura = new MaoEmControle(direita[i]); u.livre = new MaoEmControle(!direita[i]);
        }
    }

    public int quantos() { return um.length; }
    public boolean direita(int j) { return um[j].direita; }
    /** A pessoa está na imagem */
    public synchronized boolean gente(int j) { return um[j].gente; }
    /** A mão do controle também, e dá para confiar nela */
    public synchronized boolean mao(int j) { return um[j].mao; }
    public synchronized boolean a(int j) { return um[j].a; }
    public synchronized boolean b(int j) { return um[j].b; }
    /** Para onde a mão do controle aponta: x para a direita e y para cima, de -1 a 1 dentro da tela. Falso sem a mão na imagem */
    public synchronized boolean aponta(int j, float[] p) { p[0] = um[j].px; p[1] = um[j].py; return um[j].aponta; }

    public void le(int j, long nanos, float[] g) { um[j].segura.le(nanos, g); }
    public void sensores(int j, long nanos, float[] m) { um[j].segura.sensores(nanos, m); }
    /** m tem 7 lugares: o último é quanto o controle está girado em volta da linha para onde aponta */
    public void sensoresSemRolar(int j, long nanos, float[] m) { um[j].segura.sensoresSemRolar(nanos, m); }
    public void outraMao(int j, long nanos, float[] m) { um[j].livre.sensores(nanos, m); }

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
            a = c.y[PULSO + l] < c.y[NARIZ] - 0.15f * tronco && c.y[COTOVELO + l] < c.y[OMBRO + l] + (u.a ? 0.15f : 0) * tronco;
            b = !a && fora > (u.b ? 0.5f : 0.65f) * tronco && Math.abs(alto) < (u.b ? 0.45f : 0.3f) * tronco;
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
        double dt = u.antes == Long.MIN_VALUE ? 1 : (nanos - u.antes) / 1e9, d = Math.hypot(x - u.px, y - u.py);
        float k = (float) (1 - Math.exp(-Math.max(0, dt) / (d > 0.35 ? 0.04 : 0.16)));   // parada, a mira não treme; num gesto largo, acompanha
        u.px += (x - u.px) * k; u.py += (y - u.py) * k;
        u.antes = nanos; u.aponta = true;
    }

    private static float tronco(AchaCorpo.Corpo c) {
        return (float) Math.hypot((c.x[OMBRO] + c.x[OMBRO + 1] - c.x[QUADRIL] - c.x[QUADRIL + 1]) / 2, (c.y[OMBRO] + c.y[OMBRO + 1] - c.y[QUADRIL] - c.y[QUADRIL + 1]) / 2);
    }
}
