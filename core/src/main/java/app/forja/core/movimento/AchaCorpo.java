// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.core.movimento;

import java.nio.ByteBuffer;

/**
 * Acha uma pessoa numa imagem da câmera, com os dois modelos leves do BlazePose (Google, Apache-2.0): um procura o corpo na imagem inteira, só quando não há um
 * sendo seguido, e o outro lê 33 pontos num recorte em volta dele. As contas em volta dos modelos (âncoras, recorte, pontos de volta à imagem) seguem as do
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
    }

    private final Modelos modelos;
    private final ByteBuffer dentroProcura, dentroPontos;
    private final float[] caixas = new float[CAIXAS * 12], notas = new float[CAIXAS], pts = new float[39 * 5], mundo = new float[39 * 3];
    private final float[] ancoras = ancoras();
    /** O recorte em volta do corpo: centro, lado e giro, na imagem em pé */
    private float cx, cy, lado, ang;
    private boolean seguindo;
    /** Quantas vezes o modelo de procura rodou, para medir o peso */
    public int procuras;

    public AchaCorpo(Modelos m) {
        modelos = m;
        dentroProcura = ByteBuffer.allocateDirect(LADO_PROCURA * LADO_PROCURA * 3 * 4).order(java.nio.ByteOrder.nativeOrder());
        dentroPontos = ByteBuffer.allocateDirect(LADO_PONTOS * LADO_PONTOS * 3 * 4).order(java.nio.ByteOrder.nativeOrder());
    }

    public boolean seguindo() { return seguindo; }
    public void esquece() { seguindo = false; }

    /** Falso quando não há ninguém na imagem */
    public boolean acha(Imagem im, Corpo c) {
        if (!seguindo && !procura(im)) return false;
        recorta(im, cx, cy, lado, ang, LADO_PONTOS, 0, 1, dentroPontos);
        float nota = modelos.pontos(dentroPontos, pts, mundo);
        if (!(nota >= 0.5f)) { seguindo = false; return false; }
        float cos = (float) Math.cos(ang), sen = (float) Math.sin(ang);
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
        seguindo = recorte(x0, y0, x1, y1, im);
        return true;
    }

    private boolean recorte(float x0, float y0, float x1, float y1, Imagem im) {
        float d = (float) Math.hypot(x1 - x0, y1 - y0);
        cx = x0; cy = y0; lado = 2 * d * 1.25f;
        ang = (float) (Math.PI / 2 - Math.atan2(-(y1 - y0), x1 - x0));
        ang -= (float) (2 * Math.PI * Math.floor((ang + Math.PI) / (2 * Math.PI)));
        int l = im.larguraEmPe(), a = im.alturaEmPe();
        return lado > 40 && lado < 4 * Math.max(l, a) && cx > -l * 0.2f && cx < l * 1.2f && cy > -a * 0.2f && cy < a * 1.2f;
    }

    private boolean procura(Imagem im) {
        procuras++;
        int l = im.larguraEmPe(), a = im.alturaEmPe();
        // uma vez na imagem inteira, outra só no meio dela, mais de perto: quem está longe é pequeno demais para o modelo
        float m = Math.max(l, a) * (procuras % 2 == 1 ? 1 : 0.6f);
        recorta(im, l / 2f, a / 2f, m, 0, LADO_PROCURA, -1, 1, dentroProcura);
        modelos.procura(dentroProcura, caixas, notas);
        int k = -1;
        for (int i = 0; i < CAIXAS; i++) if (k < 0 || notas[i] > notas[k]) k = i;
        if (sig(notas[k]) < 0.5f) return false;
        // 0 a 3 são a caixa do rosto; depois vêm o meio do quadril e o ponto que dá o tamanho e o giro do corpo
        float ex = ancoras[k * 2], ey = ancoras[k * 2 + 1];
        float qx = caixas[k * 12 + 4] / LADO_PROCURA + ex, qy = caixas[k * 12 + 5] / LADO_PROCURA + ey, tx = caixas[k * 12 + 6] / LADO_PROCURA + ex, ty = caixas[k * 12 + 7] / LADO_PROCURA + ey;
        float dx = l / 2f - m / 2f, dy = a / 2f - m / 2f;
        return recorte(qx * m + dx, qy * m + dy, tx * m + dx, ty * m + dy, im);
    }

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
        int L = im.larguraEmPe(), A = im.alturaEmPe(), w = im.largura, h = im.altura, giro = ((im.giro % 360) + 360) % 360;
        float cos = (float) Math.cos(ang) * lado / n, sen = (float) Math.sin(ang) * lado / n, k = (ate - de) / 255f;
        for (int j = 0; j < n; j++) {
            float v = j + 0.5f - n / 2f, u0 = 0.5f - n / 2f;
            float px = cx + u0 * cos - v * sen - 0.5f, py = cy + u0 * sen + v * cos - 0.5f;
            for (int i = 0, o = 0; i < n; i++, px += cos, py += sen, o += 3) {
                if (px < -0.5f || py < -0.5f || px > L - 0.5f || py > A - 0.5f) { linha[o] = linha[o + 1] = linha[o + 2] = de; continue; }
                float sx, sy;   // da imagem em pé para a do sensor
                switch (giro) {
                    case 90: sx = py; sy = h - 1 - px; break;
                    case 180: sx = w - 1 - px; sy = h - 1 - py; break;
                    case 270: sx = w - 1 - py; sy = px; break;
                    default: sx = px; sy = py;
                }
                sx = sx < 0 ? 0 : sx > w - 1 ? w - 1 : sx; sy = sy < 0 ? 0 : sy > h - 1 ? h - 1 : sy;
                int x0 = (int) sx, y0 = (int) sy, x1 = x0 + 1 < w ? x0 + 1 : x0, y1 = y0 + 1 < h ? y0 + 1 : y0;
                float ax = sx - x0, ay = sy - y0;
                int b0 = y0 * im.linhaY, b1 = y1 * im.linhaY;
                float c0 = (im.y[b0 + x0] & 255) * (1 - ax) + (im.y[b0 + x1] & 255) * ax, c1 = (im.y[b1 + x0] & 255) * (1 - ax) + (im.y[b1 + x1] & 255) * ax;
                float y = c0 * (1 - ay) + c1 * ay;
                int q = (y0 >> 1) * im.linhaUV + (x0 >> 1) * im.passoUV;
                float cb = (im.u[q] & 255) - 128, cr = (im.v[q] & 255) - 128;
                linha[o] = de + k * lim(y + 1.402f * cr);
                linha[o + 1] = de + k * lim(y - 0.344136f * cb - 0.714136f * cr);
                linha[o + 2] = de + k * lim(y + 1.772f * cb);
            }
            f.put(linha);
        }
        ((java.nio.Buffer) out).rewind();   // no Android o rewind é de Buffer
    }
    private static float lim(float x) { return x < 0 ? 0 : x > 255 ? 255 : x; }
}
