// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.ps3;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/** O controle do PS3 na tela: direcional, quatro botões, dois analógicos, L e R. O dedo desliza entre os botões; dois toques seguidos num analógico apertam L3 ou R3 */
final class Toque extends View {
    static final int SELECT = 1, L3 = 2, R3 = 4, START = 8, CIMA = 0x10, DIR = 0x20, BAIXO = 0x40, ESQ = 0x80,
            L2 = 0x100, R2 = 0x200, L1 = 0x400, R1 = 0x800, TRIANGULO = 0x1000, CIRCULO = 0x2000, XIS = 0x4000, QUADRADO = 0x8000;
    private static final int[] ORDEM = {CIRCULO, XIS, TRIANGULO, QUADRADO, L1, R1, L2, R2, SELECT, START};
    private static final String[] NOMES = {"", "", "", "", "L1", "R1", "L2", "R2", "Select", "Start"};
    private static final int[] CORES = {0xE8727C, 0x7FA8F0, 0x5FC9A6, 0xD98BC8};

    interface Mudou { void mudou(int botoes, float lx, float ly, float rx, float ry); }
    private final Mudou mudou; private final Runnable menu;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), t = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path s = new Path();
    private final RectF[] onde = new RectF[ORDEM.length];
    private final RectF cruz = new RectF(), botaoMenu = new RectF();
    private final RectF[] bola = {new RectF(), new RectF()};
    private final int[] dedo = {-1, -1}; private final float[] ex = new float[2], ey = new float[2]; private final long[] ultimo = new long[2]; private final int[] preso = new int[2];
    private int bits;
    private int mE, mC, mD, mB;
    float tamanho = 1, forca = .45f; boolean vibra = true;

    Toque(Context c, Mudou m, Runnable menu) {
        super(c);
        mudou = m; this.menu = menu;
        for (int i = 0; i < onde.length; i++) onde[i] = new RectF();
        t.setTextAlign(Paint.Align.CENTER);
        t.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        setContentDescription("Botões do PS3");
    }
    void margens(int e, int c, int d, int b) { mE = e; mC = c; mD = d; mB = b; arruma(); }

    void arruma() {
        float d = getResources().getDisplayMetrics().density, w = getWidth(), h = getHeight();
        if (w == 0) return;
        float u = Math.min(d * 54 * tamanho, Math.min(w, h) * .155f * tamanho), e = Math.max(mE, d * 16), r = w - Math.max(mD, d * 16), b = h - Math.max(mB, d * 12), c = Math.max(mC, d * 10);
        float raio = u * 1.3f, bas = u * 1.15f;
        // L e R em cima, os botões no meio, os analógicos embaixo e mais para dentro
        float ow = u * 1.45f, oh = u * .66f;
        onde[6].set(e, c, e + ow, c + oh); onde[4].set(e + ow + d * 8, c, e + ow * 2 + d * 8, c + oh);
        onde[7].set(r - ow, c, r, c + oh); onde[5].set(r - ow * 2 - d * 8, c, r - ow - d * 8, c + oh);
        float cy = Math.max(c + oh + raio + d * 14, b - bas * 2 - raio * .55f - d * 6);
        cruz.set(e, cy - raio, e + raio * 2, cy + raio);
        float ax = r - raio, ab = u * .9f;
        poe(0, ax + ab, cy, u * .47f); poe(1, ax, cy + ab, u * .47f); poe(2, ax, cy - ab, u * .47f); poe(3, ax - ab, cy, u * .47f);
        float by = b - bas, dx = raio * 2 + bas * .72f;
        bola[0].set(e + dx - bas + d * 10, by - bas, e + dx + bas + d * 10, by + bas);
        bola[1].set(r - dx - bas - d * 10, by - bas, r - dx + bas - d * 10, by + bas);
        float mw = u * 1.25f, mh = u * .5f, q = d * 40;
        onde[8].set(w / 2 - mw - d * 8, b - mh, w / 2 - d * 8, b); onde[9].set(w / 2 + d * 8, b - mh, w / 2 + mw + d * 8, b);
        botaoMenu.set(w / 2 - q / 2, c, w / 2 + q / 2, c + q);
        invalidate();
    }
    private void poe(int i, float x, float y, float r) { onde[i].set(x - r, y - r, x + r, y + r); }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { arruma(); }
    private static int cor(int rgb, int a) { return Math.max(0, Math.min(255, a)) << 24 | rgb & 0xffffff; }

    @Override protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        int cheio = Math.round(255 * Math.min(1, forca + .25f)), leve = Math.round(255 * forca * .42f);
        p.setStrokeWidth(d * 1.6f);
        float x = cruz.centerX(), y = cruz.centerY(), r = cruz.width() / 2, w = r * .34f;
        roda(c, x, y, r, leve);
        int[] lados = {CIMA, DIR, BAIXO, ESQ};
        for (int i = 0; i < 4; i++) {
            c.save(); c.rotate(90 * i, x, y);
            s.reset(); s.moveTo(x, y - r * .86f); s.lineTo(x + w, y - r * .5f); s.lineTo(x - w, y - r * .5f); s.close();
            p.setStyle(Paint.Style.FILL); p.setColor((bits & lados[i]) != 0 ? cor(0x5CE1FF, 255) : cor(0xEAF4FF, cheio)); c.drawPath(s, p);
            c.restore();
        }
        for (int i = 0; i < 2; i++) {
            float bx = bola[i].centerX(), by = bola[i].centerY(), br = bola[i].width() / 2;
            roda(c, bx, by, br, leve);
            p.setStyle(Paint.Style.FILL); p.setColor(preso[i] != 0 ? cor(0x5CE1FF, 255) : dedo[i] >= 0 ? cor(0x5CE1FF, 200) : cor(0xEAF4FF, leve + 60)); c.drawCircle(bx + ex[i] * br * .6f, by + ey[i] * br * .6f, br * .42f, p);
        }
        for (int i = 0; i < onde.length; i++) {
            RectF o = onde[i]; boolean on = (bits & ORDEM[i]) != 0; float canto = o.height() / 2;
            p.setStyle(Paint.Style.FILL); p.setColor(on ? cor(i < 4 ? CORES[i] : 0x5CE1FF, 210) : cor(0x0C1830, leve)); c.drawRoundRect(o, canto, canto, p);
            p.setStyle(Paint.Style.STROKE); p.setColor(cor(0xEAF4FF, on ? 255 : leve + 40)); c.drawRoundRect(o, canto, canto, p);
            if (i >= 4) { t.setTextSize(o.height() * .5f); t.setColor(cor(0xF4F9FF, on ? 255 : cheio)); c.drawText(NOMES[i], o.centerX(), o.centerY() - (t.ascent() + t.descent()) / 2, t); continue; }
            float a = o.width() * .22f, mx = o.centerX(), my = o.centerY();
            p.setStrokeWidth(d * 2.4f); p.setColor(on ? cor(0xFFFFFF, 255) : cor(CORES[i], Math.min(255, cheio + 40)));
            if (i == 0) c.drawCircle(mx, my, a, p); else if (i == 1) { c.drawLine(mx - a, my - a, mx + a, my + a, p); c.drawLine(mx - a, my + a, mx + a, my - a, p); }
            else if (i == 2) { s.reset(); s.moveTo(mx, my - a * 1.15f); s.lineTo(mx + a * 1.1f, my + a * .8f); s.lineTo(mx - a * 1.1f, my + a * .8f); s.close(); c.drawPath(s, p); } else c.drawRect(mx - a, my - a, mx + a, my + a, p);
            p.setStrokeWidth(d * 1.6f);
        }
        roda(c, botaoMenu.centerX(), botaoMenu.centerY(), botaoMenu.width() / 2, leve);
        p.setStyle(Paint.Style.FILL); p.setColor(cor(0xF4F9FF, cheio));
        for (int k = -1; k <= 1; k++) c.drawRoundRect(botaoMenu.centerX() - d * 8, botaoMenu.centerY() + k * d * 5.5f - d, botaoMenu.centerX() + d * 8, botaoMenu.centerY() + k * d * 5.5f + d, d, d, p);
    }
    private void roda(Canvas c, float x, float y, float r, int leve) {
        p.setStyle(Paint.Style.FILL); p.setColor(cor(0x0C1830, leve)); c.drawCircle(x, y, r, p);
        p.setStyle(Paint.Style.STROKE); p.setColor(cor(0xBFDCFF, leve + 20)); c.drawCircle(x, y, r, p);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int acao = e.getActionMasked(), q = e.getActionIndex(), b = 0;
        boolean acabou = acao == MotionEvent.ACTION_UP || acao == MotionEvent.ACTION_CANCEL;
        if (acao == MotionEvent.ACTION_DOWN || acao == MotionEvent.ACTION_POINTER_DOWN) {
            float x = e.getX(q), y = e.getY(q);
            if (perto(botaoMenu, x, y, 1.2f)) { solta(); menu.run(); return true; }
            for (int i = 0; i < 2; i++) if (dedo[i] < 0 && perto(bola[i], x, y, 1.2f)) {
                dedo[i] = e.getPointerId(q);
                if (e.getEventTime() - ultimo[i] < 280) preso[i] = i == 0 ? L3 : R3;
                ultimo[i] = e.getEventTime(); treme(); break;
            }
        }
        for (int i = 0; i < 2; i++) if (dedo[i] >= 0 && (acabou || acao == MotionEvent.ACTION_POINTER_UP && e.getPointerId(q) == dedo[i])) { dedo[i] = -1; ex[i] = ey[i] = 0; preso[i] = 0; }
        if (!acabou) for (int i = 0; i < e.getPointerCount(); i++) {
            if (acao == MotionEvent.ACTION_POINTER_UP && i == q) continue;
            int id = e.getPointerId(i), k = id == dedo[0] ? 0 : id == dedo[1] ? 1 : -1;
            if (k < 0) { b |= em(e.getX(i), e.getY(i)); continue; }
            float r = bola[k].width() / 2 * .85f, x = (e.getX(i) - bola[k].centerX()) / r, y = (e.getY(i) - bola[k].centerY()) / r, z = (float) Math.hypot(x, y);
            if (z > 1) { x /= z; y /= z; }
            ex[k] = z < .08f ? 0 : x; ey[k] = z < .08f ? 0 : y;
        }
        if ((b & ~bits) != 0) treme();
        bits = b;
        mudou.mudou(bits | preso[0] | preso[1], ex[0], ey[0], ex[1], ey[1]);
        invalidate();
        return true;
    }
    private void treme() { if (vibra) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); }
    void solta() { bits = 0; for (int i = 0; i < 2; i++) { dedo[i] = -1; ex[i] = ey[i] = 0; preso[i] = 0; } mudou.mudou(0, 0, 0, 0, 0); invalidate(); }
    private static boolean perto(RectF o, float x, float y, float k) { float dx = x - o.centerX(), dy = y - o.centerY(), r = o.width() / 2 * k; return dx * dx + dy * dy < r * r; }
    private int em(float x, float y) {
        float dx = x - cruz.centerX(), dy = y - cruz.centerY(), r = cruz.width() / 2, q = dx * dx + dy * dy;
        if (q < r * r * 1.25f) {
            if (q < r * r * .045f) return 0;
            int o = (int) Math.floor((Math.toDegrees(Math.atan2(dy, dx)) + 360 + 22.5) / 45) % 8;
            return new int[] {DIR, DIR | BAIXO, BAIXO, BAIXO | ESQ, ESQ, ESQ | CIMA, CIMA, CIMA | DIR}[o];
        }
        int b = 0;
        for (int i = 0; i < 4; i++) if (perto(onde[i], x, y, 1.36f)) b |= ORDEM[i];
        if (b != 0) return b;
        float f = 8 * getResources().getDisplayMetrics().density;
        for (int i = 4; i < onde.length; i++) if (x > onde[i].left - f && x < onde[i].right + f && y > onde[i].top - f && y < onde[i].bottom + f) return ORDEM[i];
        return 0;
    }
}
