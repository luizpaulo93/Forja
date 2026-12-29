// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/**
 * O fundo de abrir um jogo, o mesmo em todos os consoles: o azul do Forja, com tochas de fogo azul passando devagar, bem claras. Os quadros do fogo são desenhados
 * uma vez só e reaproveitados, trinta vezes por segundo no máximo, e nada se mexe depois que a imagem do jogo aparece ou com as animações do Android desligadas.
 * Anda pelo relógio do aparelho: duas telas abertas uma depois da outra mostram as tochas no mesmo lugar.
 */
public final class Tochas extends View {
    static final int TOPO = 0xFF1B55B8, MEIO = 0xFF103A86, PE = 0xFF0A2150;
    private static final int QUADROS = 10, LADO = 120, ALTO = 190;   // uma tocha, em unidades do desenho
    private static final float PASSO_X = 190, PASSO_Y = 164;       // a distância entre elas, em dp
    private static Bitmap[] fogo;                                  // os quadros, iguais em todas as telas deste processo
    private static float fogoEm;

    private final Paint chao = new Paint(), tocha = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF onde = new RectF();
    private final float dp;
    private boolean quer = true, posto;
    private final Runnable passo = this::passa;

    public Tochas(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** false: param onde estão */
    public void anda(boolean sim) { quer = sim; ve(); }

    private void ve() {
        boolean vai = quer && isAttachedToWindow() && ValueAnimator.areAnimatorsEnabled();
        if (vai == posto) return;
        posto = vai;
        removeCallbacks(passo);
        if (vai) postOnAnimation(passo);
    }
    private void passa() { if (!posto) return; if (isShown()) invalidate(); postOnAnimationDelayed(passo, 30); }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); ve(); }
    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); posto = false; removeCallbacks(passo); }
    @Override protected void onSizeChanged(int w, int h, int aw, int ah) { chao.setShader(new LinearGradient(0, 0, w * 0.35f, h, new int[] {TOPO, MEIO, PE}, new float[] {0, 0.45f, 1}, Shader.TileMode.CLAMP)); }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        c.drawRect(0, 0, w, h, chao);
        Bitmap[] q = quadros(dp);
        double t = SystemClock.uptimeMillis() / 1000.0;
        float px = PASSO_X * dp, py = PASSO_Y * dp;
        int colunas = (int) Math.ceil(w / px) + 2, linhas = (int) Math.ceil(h / py) + 2;
        double volta = (double) colunas * px, sobe = (double) linhas * py;
        for (int l = 0; l < linhas; l++) for (int k = 0; k < colunas; k++) {
            int s = (l * 73 + k * 151 + l * k * 31) & 0xFFFF;   // sempre a mesma variação para a mesma tocha
            float jx = ((s % 17) / 16f - 0.5f) * 0.5f, jy = ((s / 17 % 13) / 12f - 0.5f) * 0.45f, tam = (0.62f + (s / 7 % 11) / 10f * 0.55f) * dp;
            double x = (k + (l & 1) * 0.5 + jx) * px + t * (9 + 5 * (l % 3)) * dp, y = (l + jy) * py - t * 5 * dp;
            x = (x % volta + volta) % volta - px;
            y = (y % sobe + sobe) % sobe - py * 0.8;
            float lw = LADO * tam * 0.76f, lh = ALTO * tam * 0.76f;
            // mais apagadas atrás da capa e do que está escrito, no meio da tela
            float mx = ((float) x + lw / 2 - w / 2f) / (190 * dp), my = ((float) y + lh / 2 - h / 2f) / (230 * dp), longe = Math.min(1, mx * mx + my * my);
            tocha.setAlpha((int) ((66 + s / 5 % 40) * (0.38f + 0.62f * longe)));
            onde.set((float) x, (float) y, (float) x + lw, (float) y + lh);
            c.drawBitmap(q[(int) ((t * 9 + s % QUADROS) % QUADROS)], null, onde, tocha);
        }
    }

    private static synchronized Bitmap[] quadros(float dp) {
        if (fogo != null && fogoEm == dp) return fogo;
        float e = Math.min(2.4f, dp) * 0.86f;
        Bitmap[] b = new Bitmap[QUADROS];
        for (int i = 0; i < QUADROS; i++) {
            b[i] = Bitmap.createBitmap(Math.round(LADO * e), Math.round(ALTO * e), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b[i]);
            c.scale(e, e);
            tocha(c, 2 * Math.PI * i / QUADROS);
        }
        fogo = b; fogoEm = dp;
        return b;
    }

    /** Uma tocha acesa, em 120 por 190; v: em que ponto da volta o fogo está, de 0 a 2 pi */
    private static void tocha(Canvas c, double v) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(60, 62, 60, new int[] {0xB04FB4FF, 0x003F8CFF}, null, Shader.TileMode.CLAMP));   // o clarão
        c.drawCircle(60, 62, 60, p);
        p.setShader(null);
        Path f = new Path();
        f.moveTo(52, 112); f.lineTo(68, 112); f.lineTo(63.5f, 186); f.quadTo(60, 190, 56.5f, 186); f.close();   // o cabo
        p.setColor(0x9A9CC3F5); c.drawPath(f, p);
        f.rewind(); f.moveTo(38, 92); f.lineTo(82, 92); f.quadTo(80, 112, 68, 118); f.lineTo(52, 118); f.quadTo(40, 112, 38, 92); f.close();   // a boca
        p.setColor(0xB4B4D2FA); c.drawPath(f, p);
        float vento = (float) Math.sin(v) * 5, alto = 78 + (float) Math.sin(2 * v + 1) * 5;
        chama(c, p, f, 47, 94, 12, alto * 0.62f + (float) Math.sin(v + 2) * 4, vento * 0.6f, 0xFF62A8FF);
        chama(c, p, f, 73, 94, 12, alto * 0.66f + (float) Math.sin(v + 4) * 4, vento * 0.8f, 0xFF62A8FF);
        chama(c, p, f, 60, 96, 21, alto, vento, 0xFF7CC8FF);
        chama(c, p, f, 60, 96, 14, alto * 0.7f, vento * 0.8f, 0xFFBCECFF);
        chama(c, p, f, 60, 96, 8, alto * 0.42f, vento * 0.5f, 0xFFFFFFFF);
    }

    private static void chama(Canvas c, Paint p, Path f, float x, float pe, float largo, float alto, float vento, int cor) {
        f.rewind();
        f.moveTo(x + vento, pe - alto);
        f.cubicTo(x + largo * 0.25f + vento * 0.6f, pe - alto * 0.68f, x + largo, pe - alto * 0.55f, x + largo, pe - alto * 0.22f);
        f.cubicTo(x + largo, pe, x + largo * 0.5f, pe + 2, x, pe + 2);
        f.cubicTo(x - largo * 0.5f, pe + 2, x - largo, pe, x - largo, pe - alto * 0.24f);
        f.cubicTo(x - largo, pe - alto * 0.46f, x - largo * 0.55f + vento * 0.4f, pe - alto * 0.56f, x - largo * 0.42f + vento * 0.5f, pe - alto * 0.74f);
        f.cubicTo(x - largo * 0.3f, pe - alto * 0.62f, x - largo * 0.12f, pe - alto * 0.72f, x + vento, pe - alto);
        f.close();
        p.setColor(cor);
        c.drawPath(f, p);
    }
}
