// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.celular;

import app.forja.core.movimento.Jogadores;

/**
 * A câmera e um celular fazendo o mesmo Wii Remote: a força e o giro vêm do corpo, e o ponteiro, do celular. O jogo endireita o ponteiro pela gravidade que o controle marca,
 * e larga os pontos da barra que não batem com ela. Por isso os pontos do celular são girados para a gravidade do corpo; e, com o corpo parado e a pessoa apontando, como nos
 * menus, o controle inteiro passa a ser o celular. Ele faz o movimento também enquanto a câmera não vê a mão.
 */
public final class Juntos {
    private static final double G = NaMao.G, ESPERA = 0.35, PASSA = 0.15;
    private static final long SEM_MAO = 2_000_000_000L, PARADO = 3_000_000_000L;
    private final Jogadores corpo;
    private final Celulares celulares;
    private final Um[] um;
    private static final class Um {
        /** Quanto vale o celular, de 0 a 1, e há quanto tempo ele pede */
        double vale = 1, pede;
        double giro, agita = 9;
        /** Para onde fica o alto, na roda em volta da linha do controle: o que o jogo deve ter entendido da gravidade */
        double altoX, altoZ = 1;
        long antes = Long.MIN_VALUE, viu = Long.MIN_VALUE, mexeu = Long.MIN_VALUE;
    }
    private final float[] c = new float[6];

    public Juntos(Jogadores corpo, Celulares celulares) {
        this.corpo = corpo; this.celulares = celulares;
        um = new Um[corpo.quantos()];
        for (int i = 0; i < um.length; i++) um[i] = new Um();
    }

    /** m recebe a força e o giro, como em Fonte.sensores, e p os dois pontos, como em Celulares.barra. Chamado de uma linha só, muitas vezes por segundo */
    public void mede(int j, long nanos, float[] m, float[] p) {
        Um u = um[j];
        double dt = u.antes == Long.MIN_VALUE ? 0 : Math.max(0, Math.min(0.1, (nanos - u.antes) / 1e9));
        u.antes = nanos;
        corpo.sensores(j, nanos, m);
        celulares.sensores(j, nanos, c);
        celulares.barra(j, nanos, p);
        if (corpo.mao(j)) u.viu = nanos;

        u.giro += (Math.sqrt(c[3] * c[3] + c[4] * c[4] + c[5] * c[5]) - u.giro) * (1 - Math.exp(-dt / 0.15));
        if (u.giro > 0.06 || celulares.botoes(j) != 0) u.mexeu = nanos;   // largado na mesa, ele não aponta nada
        double agita = Math.abs(Math.sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]) - G) / 2.5 + Math.sqrt(m[3] * m[3] + m[4] * m[4] + m[5] * m[5]) / 2;
        u.agita += (agita - u.agita) * (1 - Math.exp(-dt / (agita > u.agita ? 0.05 : 0.3)));
        boolean semMao = u.viu == Long.MIN_VALUE || nanos - u.viu > SEM_MAO;
        boolean aponta = (p[2] > 0 || p[5] > 0) && u.mexeu != Long.MIN_VALUE && nanos - u.mexeu < PARADO && u.giro < 3 && u.agita < 1;
        u.pede = aponta ? u.pede + dt : 0;
        double quer = semMao || u.pede > ESPERA ? 1 : 0;
        u.vale = quer > u.vale ? Math.min(1, u.vale + dt / PASSA) : Math.max(quer, u.vale - dt / PASSA);

        float v = (float) u.vale;
        for (int i = 0; i < 6; i++) m[i] += (c[i] - m[i]) * v;
        // com a mão quase a prumo a gravidade não diz o lado: pesa pouco, e fica o de antes
        double f = Math.hypot(m[0], m[2]) / G;
        if (f > 0.05 && f < 2) {
            double w = f > 1 ? 2 - f : f, k = (1 - Math.exp(-dt / 0.05)) * w * w;
            u.altoX += (m[0] / G / f - u.altoX) * k; u.altoZ += (m[2] / G / f - u.altoZ) * k;
        }
        if (v < 1) gira(p, Math.atan2(u.altoX, u.altoZ));
    }

    /** Gira os dois pontos em volta do meio da vista até a barra ficar como ficaria para um controle com o alto naquela direção: 0 com os botões para cima, positivo para a direita dele */
    static void gira(float[] p, double alto) {
        if (p[2] == 0 || p[5] == 0) { p[2] = p[5] = 0; return; }   // com um ponto só não dá para saber o lado
        double ax = (p[0] - 0.5) / NaMao.LARGO, az = (p[1] - 0.5) / NaMao.ALTO, bx = (p[3] - 0.5) / NaMao.LARGO, bz = (p[4] - 0.5) / NaMao.ALTO;
        double a = alto - Math.atan2(az - bz, bx - ax), s = Math.sin(a), co = Math.cos(a);
        ponto(p, 0, ax * co + az * s, az * co - ax * s);
        ponto(p, 3, bx * co + bz * s, bz * co - bx * s);
    }
    private static void ponto(float[] p, int k, double x, double z) {
        double h = 0.5 + NaMao.LARGO * x, v = 0.5 + NaMao.ALTO * z;
        boolean vista = h >= 0 && h < 1 && v >= 0 && v < 1;
        p[k] = vista ? (float) h : 0; p[k + 1] = vista ? (float) v : 0; if (!vista) p[k + 2] = 0;
    }
}
