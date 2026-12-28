package app.forja.tela;

/** O lugar do painel de desempenho no jogo: ao lado dos botões da tela, nunca em cima deles. TouchControls diz onde estão os botões, e Hud pergunta onde cabe. */
public final class Painel {
    private Painel() {}

    /** cx, cy e raio de cada botão, em pixels da tela; o primeiro é o botão de mostrar e esconder. Vazio sem botões na tela */
    public static volatile float[] ocupado = {};

    /** Forja: a borda esquerda livre mais perto de x0 para um painel de w por h em y0, andando só para dir (1 direita, -1 esquerda); x0 quando não há lugar em tela W */
    public static float livre(float x0, float y0, float w, float h, int dir, float gap, float W) {
        float[] o = ocupado;
        for (int de = 0; de <= 3; de += 3) {   // primeiro sem cobrir nada; sem lugar, só os botões do jogo contam
            float x = x0;
            boolean bateu = true;
            for (int volta = 0; bateu && volta < 40; volta++) {
                bateu = false;
                for (int i = de; i + 2 < o.length; i += 3) {
                    if (o[i + 2] <= 0) continue;
                    float l = o[i] - o[i + 2] - gap, r = o[i] + o[i + 2] + gap, t = o[i + 1] - o[i + 2], b = o[i + 1] + o[i + 2];
                    if (x + w <= l + 0.5f || x >= r - 0.5f || y0 + h <= t || y0 >= b) continue;
                    x = dir > 0 ? r : l - w;
                    bateu = true;
                }
            }
            if (!bateu && x >= 0 && x + w <= W && Math.abs(x - x0) < W * 0.6f) return x;
        }
        return x0;
    }
}
