// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.retro;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.function.IntConsumer;

/**
 * O controle do Super Nintendo na tela. O dedo desliza entre os botões, o direcional tem oito direções, e um toque entre dois botões de ação aperta os dois.
 * Deitado, fica sobre as laterais; em pé, embaixo da imagem.
 */
final class Toque extends View {
    /** Os números dos botões na libretro */
    static final int B = 0, Y = 1, SELECT = 2, START = 3, CIMA = 4, BAIXO = 5, ESQ = 6, DIR = 7, A = 8, X = 9, L = 10, R = 11;
    static final int MENU = 30, RAPIDO = 29;
    private static final int[] ORDEM = {A, B, X, Y, L, R, SELECT, START, MENU, RAPIDO};
    private static final String[] NOMES = {"A", "B", "X", "Y", "L", "R", "Select", "Start", "", ""};
    /** As cores dos botões do console de cá e do Japão, por dentro do contorno */
    private static final int[] CORES = {0xFFE0525C, 0xFFE8C04A, 0xFF4F7FE8, 0xFF4DB072, 0, 0, 0, 0, 0, 0};

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), t = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF[] onde = new RectF[ORDEM.length];
    private final RectF cruz = new RectF();
    private final Path seta = new Path();
    private final IntConsumer mudou; private final Runnable menu; private final java.util.function.Consumer<Boolean> rapido;
    private int bits;
    private boolean acelerando;
    float tamanho = 1, forca = .45f; boolean vibra = true;
    private int margemE, margemD, margemC, margemB;

    Toque(Context c, IntConsumer mudou, Runnable menu, java.util.function.Consumer<Boolean> rapido) {
        super(c);
        this.mudou = mudou; this.menu = menu; this.rapido = rapido;
        for (int i = 0; i < onde.length; i++) onde[i] = new RectF();
        t.setTextAlign(Paint.Align.CENTER);
        t.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        setHapticFeedbackEnabled(true);
        setContentDescription("Botões do Super Nintendo");
    }

    void margens(int e, int c, int d, int b) { margemE = e; margemC = c; margemD = d; margemB = b; arruma(); }
    void acelerando(boolean on) { acelerando = on; invalidate(); }

    void arruma() {
        float d = getResources().getDisplayMetrics().density, w = getWidth(), h = getHeight();
        if (w == 0) return;
        boolean pe = h > w;
        float u = Math.min(d * 62 * tamanho, Math.min(w, h) * (pe ? .165f : .2f) * tamanho);     // um botão de ação
        float esq = Math.max(margemE, d * 14), dir = w - Math.max(margemD, d * 14), base = h - Math.max(margemB, d * 14);
        float cy = pe ? Math.min(base - u * 2.6f, h * .74f) : Math.min(base - u * 1.75f, h * .62f);
        float raio = u * 1.45f;
        if (pe) cruz.set(esq, cy - raio, esq + raio * 2, cy + raio); else cruz.set(esq + d * 6, cy - raio, esq + d * 6 + raio * 2, cy + raio);
        float ax = dir - raio - (pe ? 0 : d * 6), ab = u * .98f;
        poe(0, ax + ab, cy, u * .5f); poe(1, ax, cy + ab, u * .5f); poe(2, ax, cy - ab, u * .5f); poe(3, ax - ab, cy, u * .5f);
        float ow = u * 1.7f, oh = u * .72f, oy = pe ? cy - raio - oh - u * .55f : Math.max(margemC, d * 10) + d * 4;
        onde[4].set(cruz.left, oy, cruz.left + ow, oy + oh);
        onde[5].set(ax + raio - ow, oy, ax + raio, oy + oh);
        float mw = u * 1.15f, mh = u * .5f, my = pe ? base - mh : base - mh, meio = w / 2;
        onde[6].set(meio - mw - d * 10, my, meio - d * 10, my + mh);
        onde[7].set(meio + d * 10, my, meio + mw + d * 10, my + mh);
        float q = d * 40, topo = pe ? oy : Math.max(margemC, d * 10);
        onde[8].set(meio - q - d * 8, topo, meio - d * 8, topo + q);
        onde[9].set(meio + d * 8, topo, meio + q + d * 8, topo + q);
        invalidate();
    }
    private void poe(int i, float x, float y, float r) { onde[i].set(x - r, y - r, x + r, y + r); }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { arruma(); }

    @Override protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        int cheio = Math.round(255 * Math.min(1, forca + .25f)), leve = Math.round(255 * forca * .42f);
        p.setStrokeWidth(d * 1.6f);
        // direcional
        float x = cruz.centerX(), y = cruz.centerY(), r = cruz.width() / 2, g = r * .34f;
        p.setStyle(Paint.Style.FILL); p.setColor(cor(0x0C1830, leve)); c.drawCircle(x, y, r, p);
        p.setStyle(Paint.Style.STROKE); p.setColor(cor(0xBFDCFF, leve + 20)); c.drawCircle(x, y, r, p);
        int[] lados = {CIMA, DIR, BAIXO, ESQ};
        for (int i = 0; i < 4; i++) {
            boolean on = (bits >> lados[i] & 1) != 0;
            c.save(); c.rotate(90 * i, x, y);
            seta.reset(); seta.moveTo(x, y - r * .86f); seta.lineTo(x + g, y - r * .5f); seta.lineTo(x - g, y - r * .5f); seta.close();
            p.setStyle(Paint.Style.FILL); p.setColor(on ? cor(0x5CE1FF, 255) : cor(0xEAF4FF, cheio)); c.drawPath(seta, p);
            c.restore();
        }
        for (int i = 0; i < ORDEM.length; i++) {
            RectF o = onde[i];
            boolean on = i < 8 ? (bits >> ORDEM[i] & 1) != 0 : i == 9 && acelerando;
            float canto = i < 4 ? o.width() / 2 : o.height() / 2;
            p.setStyle(Paint.Style.FILL);
            p.setColor(on ? cor(CORES[i] == 0 ? 0x5CE1FF : CORES[i], 220) : cor(CORES[i] == 0 ? 0x0C1830 : CORES[i], leve + (CORES[i] == 0 ? 0 : 12)));
            c.drawRoundRect(o, canto, canto, p);
            p.setStyle(Paint.Style.STROKE); p.setColor(cor(0xEAF4FF, on ? 255 : leve + 40)); c.drawRoundRect(o, canto, canto, p);
            if (i < 8) {
                t.setTextSize(i < 4 ? o.height() * .42f : o.height() * (i < 6 ? .5f : .44f));
                t.setColor(cor(0xF4F9FF, on ? 255 : cheio));
                c.drawText(NOMES[i], o.centerX(), o.centerY() - (t.ascent() + t.descent()) / 2, t);
            } else if (i == 8) {
                p.setStyle(Paint.Style.FILL); p.setColor(cor(0xF4F9FF, cheio));
                for (int k = -1; k <= 1; k++) c.drawRoundRect(o.centerX() - d * 8, o.centerY() + k * d * 5.5f - d, o.centerX() + d * 8, o.centerY() + k * d * 5.5f + d, d, d, p);
            } else {
                p.setStyle(Paint.Style.FILL); p.setColor(cor(0xF4F9FF, on ? 255 : cheio));
                for (int k = 0; k < 2; k++) { float s = o.centerX() - d * 8 + k * d * 8; seta.reset(); seta.moveTo(s, o.centerY() - d * 7); seta.lineTo(s + d * 8, o.centerY()); seta.lineTo(s, o.centerY() + d * 7); seta.close(); c.drawPath(seta, p); }
            }
        }
    }
    private static int cor(int rgb, int a) { return Math.max(0, Math.min(255, a)) << 24 | rgb & 0xffffff; }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int acao = e.getActionMasked(), n = 0;
        if (acao == MotionEvent.ACTION_DOWN || acao == MotionEvent.ACTION_POINTER_DOWN) {
            int i = e.getActionIndex();
            float x = e.getX(i), y = e.getY(i);
            if (dentro(onde[8], x, y, 4)) { solta(); menu.run(); return true; }
            if (dentro(onde[9], x, y, 4)) { acelerando = !acelerando; rapido.accept(acelerando); treme(); invalidate(); }
        }
        if (acao != MotionEvent.ACTION_UP && acao != MotionEvent.ACTION_CANCEL)
            for (int i = 0; i < e.getPointerCount(); i++) if (acao != MotionEvent.ACTION_POINTER_UP || i != e.getActionIndex()) n |= em(e.getX(i), e.getY(i));
        if (n != bits) { if ((n & ~bits) != 0) treme(); bits = n; mudou.accept(n); invalidate(); }
        return true;
    }

    private void treme() { if (vibra) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); }
    void solta() { if (bits != 0) { bits = 0; mudou.accept(0); invalidate(); } }

    private int em(float x, float y) {
        float dx = x - cruz.centerX(), dy = y - cruz.centerY(), r = cruz.width() / 2, q = dx * dx + dy * dy;
        if (q < r * r * 1.7f) {                                         // um pouco além do desenho, para o polegar que escorrega
            if (q < r * r * .045f) return 0;
            int o = (int) Math.floor((Math.toDegrees(Math.atan2(dy, dx)) + 360 + 22.5) / 45) % 8;
            int[] s = {1 << DIR, 1 << DIR | 1 << BAIXO, 1 << BAIXO, 1 << BAIXO | 1 << ESQ, 1 << ESQ, 1 << ESQ | 1 << CIMA, 1 << CIMA, 1 << CIMA | 1 << DIR};
            return s[o];
        }
        int b = 0;
        for (int i = 0; i < 4; i++) { float ax = x - onde[i].centerX(), ay = y - onde[i].centerY(), ar = onde[i].width() * .68f; if (ax * ax + ay * ay < ar * ar) b |= 1 << ORDEM[i]; }
        if (b != 0) return b;
        for (int i = 4; i < 8; i++) if (dentro(onde[i], x, y, 8)) return 1 << ORDEM[i];
        return 0;
    }
    private boolean dentro(RectF o, float x, float y, int folgaDp) { float f = folgaDp * getResources().getDisplayMetrics().density; return x > o.left - f && x < o.right + f && y > o.top - f && y < o.bottom + f; }
}
