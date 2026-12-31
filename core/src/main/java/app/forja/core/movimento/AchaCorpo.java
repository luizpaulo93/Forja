// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.movimento;

import java.nio.ByteBuffer;

/**
 * Acha uma ou duas pessoas numa imagem da câmera, com os dois modelos leves do BlazePose (Google, Apache-2.0): um procura os corpos na imagem inteira, só enquanto
 * falta alguém, e o outro lê 33 pontos num recorte em volta de cada um. Cada pessoa fica com o seu número enquanto está na imagem, e quem some volta para o dele. As contas em volta dos modelos (âncoras, recorte, pontos de volta à imagem) seguem as do
 * MediaPipe. Quem roda os modelos é {@link Modelos}, para esta classe não depender do Android.
 */
public final class AchaCorpo {
    public static final int LADO_PROCURA = 224, LADO_PONTOS = 256, CAIXAS = 2254, PONTOS = 33;

    public interface Modelos {
        /** entrada: 224 x 224 RGB de -1 a 1; caixas [2254 x 12] e notas [2254], como saem do modelo */
        void procura(ByteBuffer entrada, float[] caixas, float[] notas);
        /** entrada: 256 x 256 RGB de 0 a 1; pontos [39 x 5], mundo [39 x 3]; devolve a certeza de haver um corpo, de 0 a 1 */
        float pontos(ByteBuffer entrada, float[] pontos, float[] mundo);
    }

    /** Uma imagem YUV 4:2:0 como a câmera entrega. giro: quantos graus, no sentido do relógio, a imagem precisa girar para ficar em pé */
    public static final class Imagem {
        public byte[] y, u, v;
        public int largura, altura, linhaY, linhaUV, passoUV, giro;
        public int larguraEmPe() { return giro % 180 == 0 ? largura : altura; }
        public int alturaEmPe() { return giro % 180 == 0 ? altura : largura; }
    }

    /** O corpo numa imagem: pontos em pixels da imagem em pé, e em metros com o meio do quadril na origem (x para a direita da imagem, y para baixo, z para longe) */
    public static final class Corpo {
        public final float[] x = new float[PONTOS], y = new float[PONTOS], certeza = new float[PONTOS], mx = new float[PONTOS], my = new float[PONTOS], mz = new float[PONTOS];
        public float nota;
        /** Largura e altura da imagem em pé */
        public int largura, altura;
        void copia(Corpo o) {
            System.arraycopy(o.x, 0, x, 0, PONTOS); System.arraycopy(o.y, 0, y, 0, PONTOS); System.arraycopy(o.certeza, 0, certeza, 0, PONTOS);
            System.arraycopy(o.mx, 0, mx, 0, PONTOS); System.arraycopy(o.my, 0, my, 0, PONTOS); System.arraycopy(o.mz, 0, mz, 0, PONTOS);
            nota = o.nota; largura = o.largura; altura = o.altura;
        }
    }

    private final Modelos modelos;
    private final ByteBuffer dentroProcura, dentroPontos;
    private final float[] caixas = new float[CAIXAS * 12], notas = new float[CAIXAS], pts = new float[39 * 5], mundo = new float[39 * 3];
    private final float[] ancoras = ancoras();
    /** Uma pessoa sendo seguida: o recorte em volta do corpo, com centro, lado e giro, na imagem em pé */
    private static final class Alvo {
        float cx, cy, lado, ang;
        boolean seguindo, conhecido;   // conhecido: já esteve na imagem, e cx, cy são onde foi visto por último
        void de(Alvo o) { cx = o.cx; cy = o.cy; lado = o.lado; ang = o.ang; }
    }
    private final Alvo[] alvos;
    private final Corpo troca = new Corpo();
    /** Leituras desde que a primeira pessoa entrou: se a segunda vem logo atrás, os números ainda seguem o lado de cada uma */
    private int desdeAPrimeira;
    private boolean ordenado;
    /** Quantas vezes o modelo de procura rodou, para medir o peso */
    public int procuras;

    public AchaCorpo(Modelos m) { this(m, 1); }
    public AchaCorpo(Modelos m, int pessoas) {
        modelos = m;
        alvos = new Alvo[pessoas];
        for (int i = 0; i < pessoas; i++) alvos[i] = new Alvo();
        dentroProcura = ByteBuffer.allocateDirect(LADO_PROCURA * LADO_PROCURA * 3 * 4).order(java.nio.ByteOrder.nativeOrder());
        dentroPontos = ByteBuffer.allocateDirect(LADO_PONTOS * LADO_PONTOS * 3 * 4).order(java.nio.ByteOrder.nativeOrder());
    }

    public int pessoas() { return alvos.length; }
    /** Quantas pessoas estão sendo seguidas agora */
    public int seguindo() { int n = 0; for (Alvo a : alvos) if (a.seguindo) n++; return n; }
    public void esquece() { for (Alvo a : alvos) a.seguindo = false; }
    /** O jogador 1 vira o 2, e o 2 vira o 1 */
    public void troca() {
        if (alvos.length < 2) return;
        Alvo a = alvos[0]; alvos[0] = alvos[1]; alvos[1] = a;
        ordenado = true;
    }

    /** Uma pessoa só. Falso quando não há ninguém na imagem */
    public boolean acha(Imagem im, Corpo c) { boolean[] v = new boolean[1]; acha(im, new Corpo[] {c}, v, true); return v[0]; }

    /**
     * Lê uma imagem: c[i] recebe o corpo do jogador i, e achou[i] diz se ele está nela. procura: pode rodar o modelo de procura, se faltar alguém. Quem chega sozinho é
     * o jogador 1. Quando os dois chegam quase juntos, o 1 é o da esquerda para quem se vê no espelho do cartão. Devolve quantos estão na imagem
     */
    public int acha(Imagem im, Corpo[] c, boolean[] achou, boolean procura) {
        if (procura && seguindo() < alvos.length) procura(im);
        int n = 0;
        for (int i = 0; i < alvos.length; i++) if (achou[i] = alvos[i].seguindo && le(im, alvos[i], c[i])) n++;
        // dois recortes que escorregaram para a mesma pessoa: fica o de quem já estava mais perto dela
        if (n == 2 && mesma(c[0], c[1])) { achou[1] = false; alvos[1].seguindo = false; n = 1; }
        if (alvos.length == 2 && !ordenado && alvos[0].conhecido) {
            desdeAPrimeira++;
            if (n == 2) {
                ordenado = true;
                if (desdeAPrimeira < 90 && alvos[0].cx < alvos[1].cx) {   // no espelho, a esquerda é o lado direito da imagem
                    troca();
                    troca.copia(c[0]); c[0].copia(c[1]); c[1].copia(troca);
                }
            }
        }
        return n;
    }

    /** O mesmo corpo lido duas vezes: ombros e quadris quase no mesmo lugar */
    private static boolean mesma(Corpo a, Corpo b) {
        double d = 0;
        for (int i : TRONCO) d += Math.hypot(a.x[i] - b.x[i], a.y[i] - b.y[i]) / 4;
        return d < 0.35 * Math.max(tronco(a), tronco(b));
    }
    private static final int[] TRONCO = {11, 12, 23, 24};
    private static double tronco(Corpo c) { return Math.hypot((c.x[11] + c.x[12] - c.x[23] - c.x[24]) / 2, (c.y[11] + c.y[12] - c.y[23] - c.y[24]) / 2); }

    private boolean le(Imagem im, Alvo r, Corpo c) {
        recorta(im, r.cx, r.cy, r.lado, r.ang, LADO_PONTOS, 0, 1, dentroPontos);
        float nota = modelos.pontos(dentroPontos, pts, mundo);
        if (!(nota >= 0.5f)) { r.seguindo = false; return false; }
        float cos = (float) Math.cos(r.ang), sen = (float) Math.sin(r.ang), cx = r.cx, cy = r.cy, lado = r.lado;
        c.nota = nota; c.largura = im.larguraEmPe(); c.altura = im.alturaEmPe();
        for (int i = 0; i < PONTOS; i++) {
            float x = pts[i * 5] / LADO_PONTOS - 0.5f, y = pts[i * 5 + 1] / LADO_PONTOS - 0.5f;
            c.x[i] = cx + (x * cos - y * sen) * lado;
            c.y[i] = cy + (x * sen + y * cos) * lado;
            c.certeza[i] = Math.min(sig(pts[i * 5 + 3]), sig(pts[i * 5 + 4]));
            c.mx[i] = mundo[i * 3] * cos - mundo[i * 3 + 1] * sen;
            c.my[i] = mundo[i * 3] * sen + mundo[i * 3 + 1] * cos;
            c.mz[i] = mundo[i * 3 + 2];
        }
        // os pontos 33 e 34 são o centro do corpo e a borda do círculo em volta dele: daí sai o recorte da próxima imagem
        float ax = pts[33 * 5] / LADO_PONTOS - 0.5f, ay = pts[33 * 5 + 1] / LADO_PONTOS - 0.5f, bx = pts[34 * 5] / LADO_PONTOS - 0.5f, by = pts[34 * 5 + 1] / LADO_PONTOS - 0.5f;
        float x0 = cx + (ax * cos - ay * sen) * lado, y0 = cy + (ax * sen + ay * cos) * lado, x1 = cx + (bx * cos - by * sen) * lado, y1 = cy + (bx * sen + by * cos) * lado;
        r.seguindo = recorte(r, x0, y0, x1, y1, im);
        r.conhecido = true;
        return true;
    }

    private static boolean recorte(Alvo r, float x0, float y0, float x1, float y1, Imagem im) {
        float d = (float) Math.hypot(x1 - x0, y1 - y0);
        r.cx = x0; r.cy = y0; r.lado = 2 * d * 1.25f;
        float ang = (float) (Math.PI / 2 - Math.atan2(-(y1 - y0), x1 - x0));
        r.ang = ang - (float) (2 * Math.PI * Math.floor((ang + Math.PI) / (2 * Math.PI)));
        int l = im.larguraEmPe(), a = im.alturaEmPe();
        return r.lado > 40 && r.lado < 4 * Math.max(l, a) && r.cx > -l * 0.2f && r.cx < l * 1.2f && r.cy > -a * 0.2f && r.cy < a * 1.2f;
    }

    /** Preenche os lugares vazios com quem o modelo vê e ainda não está sendo seguido */
    private void procura(Imagem im) {
        procuras++;
        int l = im.larguraEmPe(), a = im.alturaEmPe();
        // uma vez na imagem inteira, outra só no meio dela, mais de perto: quem está longe é pequeno demais para o modelo
        float m = Math.max(l, a) * (procuras % 2 == 1 ? 1 : 0.6f), dx = l / 2f - m / 2f, dy = a / 2f - m / 2f;
        recorta(im, l / 2f, a / 2f, m, 0, LADO_PROCURA, -1, 1, dentroProcura);
        modelos.procura(dentroProcura, caixas, notas);
        Alvo[] novos = new Alvo[alvos.length];
        int n = 0, faltam = alvos.length - seguindo();
        while (n < faltam) {
            int k = -1;
            for (int i = 0; i < CAIXAS; i++) if (k < 0 || notas[i] > notas[k]) k = i;
            if (!(sig(notas[k]) >= 0.5f)) break;
            notas[k] = Float.NEGATIVE_INFINITY;
            // 0 a 3 são a caixa do rosto; depois vêm o meio do quadril e o ponto que dá o tamanho e o giro do corpo
            float ex = ancoras[k * 2], ey = ancoras[k * 2 + 1];
            float qx = caixas[k * 12 + 4] / LADO_PROCURA + ex, qy = caixas[k * 12 + 5] / LADO_PROCURA + ey, tx = caixas[k * 12 + 6] / LADO_PROCURA + ex, ty = caixas[k * 12 + 7] / LADO_PROCURA + ey;
            Alvo r = new Alvo();
            if (!recorte(r, qx * m + dx, qy * m + dy, tx * m + dx, ty * m + dy, im)) continue;
            boolean repetido = false;
            for (Alvo o : alvos) repetido |= o.seguindo && junto(o, r);
            for (int i = 0; i < n; i++) repetido |= junto(novos[i], r);
            if (!repetido) novos[n++] = r;
        }
        // com os dois lugares vazios e uma pessoa só, ela volta para o número de quem estava mais perto dali
        while (n > 0) {
            int lugar = -1, qual = 0;
            float menor = 0;
            for (int i = 0; i < alvos.length; i++) if (!alvos[i].seguindo) for (int j = 0; j < n; j++) {
                float d = alvos[i].conhecido ? (float) Math.hypot(alvos[i].cx - novos[j].cx, alvos[i].cy - novos[j].cy) : 1e6f + i * 1e6f;
                if (lugar < 0 || d < menor) { lugar = i; qual = j; menor = d; }
            }
            alvos[lugar].de(novos[qual]); alvos[lugar].seguindo = true;
            novos[qual] = novos[--n];
        }
    }
    /** O quadril a menos de um quinto do recorte: é a mesma pessoa. Duas lado a lado ficam a mais do que isso */
    private static boolean junto(Alvo a, Alvo b) { return Math.hypot(a.cx - b.cx, a.cy - b.cy) < 0.2f * Math.max(a.lado, b.lado); }

    private static float sig(float x) { return (float) (1 / (1 + Math.exp(-Math.max(-100, Math.min(100, x))))); }

    /** Os centros das caixas do modelo de procura: passos de 8, 16 e três de 32, duas por casa em cada um */
    static float[] ancoras() {
        float[] r = new float[CAIXAS * 2];
        int n = 0;
        int[][] grades = {{28, 2}, {14, 2}, {7, 6}};
        for (int[] g : grades) for (int y = 0; y < g[0]; y++) for (int x = 0; x < g[0]; x++) for (int k = 0; k < g[1]; k++) { r[n++] = (x + 0.5f) / g[0]; r[n++] = (y + 0.5f) / g[0]; }
        if (n != r.length) throw new IllegalStateException("âncoras: " + n);
        return r;
    }

    /** Copia um quadrado girado da imagem em pé para a entrada de um modelo, de YUV para RGB entre de e ate. O que fica fora da imagem sai preto */
    static void recorta(Imagem im, float cx, float cy, float lado, float ang, int n, float de, float ate, ByteBuffer out) {
        ((java.nio.Buffer) out).rewind();   // no Android o rewind é de Buffer
        java.nio.FloatBuffer f = out.asFloatBuffer();
        float[] linha = new float[n * 3];
        int w = im.largura, h = im.altura, giro = ((im.giro % 360) + 360) % 360;
        float cos = (float) Math.cos(ang) * lado / n, sen = (float) Math.sin(ang) * lado / n;
        float[] cor = new float[256];
        for (int i = 0; i < 256; i++) cor[i] = de + (ate - de) * i / 255f;
        byte[] by = im.y, bu = im.u, bv = im.v;
        int ly = im.linhaY, luv = im.linhaUV, puv = im.passoUV, W = (w << 16) - 0x8000, H = (h << 16) - 0x8000;
        for (int j = 0; j < n; j++) {
            float v = j + 0.5f - n / 2f, u0 = 0.5f - n / 2f;
            float px = cx + u0 * cos - v * sen - 0.5f, py = cy + u0 * sen + v * cos - 0.5f, sx, sy, ax, ay;   // o começo da linha e o passo dela, da imagem em pé para a do sensor
            switch (giro) {
                case 90: sx = py; sy = h - 1 - px; ax = sen; ay = -cos; break;
                case 180: sx = w - 1 - px; sy = h - 1 - py; ax = -cos; ay = -sen; break;
                case 270: sx = w - 1 - py; sy = px; ax = -sen; ay = cos; break;
                default: sx = px; sy = py; ax = cos; ay = sen;
            }
            // em 65536 avos de pixel: esta conta roda 65 mil vezes por pessoa em cada imagem
            int X = Math.round(sx * 65536), Y = Math.round(sy * 65536), dx = Math.round(ax * 65536), dy = Math.round(ay * 65536);
            for (int o = 0; o < n * 3; o += 3, X += dx, Y += dy) {
                if (X < -0x8000 || Y < -0x8000 || X > W || Y > H) { linha[o] = linha[o + 1] = linha[o + 2] = de; continue; }
                int x0 = X < 0 ? 0 : X >> 16, y0 = Y < 0 ? 0 : Y >> 16, fx = X < 0 ? 0 : X >> 8 & 255, fy = Y < 0 ? 0 : Y >> 8 & 255;
                int b0 = y0 * ly + x0, lado1 = x0 + 1 < w ? 1 : 0, b1 = y0 + 1 < h ? b0 + ly : b0;
                int c0 = (by[b0] & 255) * (256 - fx) + (by[b0 + lado1] & 255) * fx, c1 = (by[b1] & 255) * (256 - fx) + (by[b1 + lado1] & 255) * fx;
                int y = c0 * (256 - fy) + c1 * fy >> 8;   // de 0 a 255 * 256
                int q = (y0 >> 1) * luv + (x0 >> 1) * puv, cb = (bu[q] & 255) - 128, cr = (bv[q] & 255) - 128;
                linha[o] = cor[lim(y + 359 * cr)];
                linha[o + 1] = cor[lim(y - 88 * cb - 183 * cr)];
                linha[o + 2] = cor[lim(y + 454 * cb)];
            }
            f.put(linha);
        }
        ((java.nio.Buffer) out).rewind();   // no Android o rewind é de Buffer
    }
    private static int lim(int x) { return x < 0 ? 0 : x > 65407 ? 255 : x + 128 >> 8; }
}
