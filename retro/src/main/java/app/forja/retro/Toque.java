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
 * O controle do Super Nintendo, do Nintendo 64 ou do PSP na tela. O dedo desliza entre os botões, o direcional tem oito direções, e um toque entre dois botões de ação aperta os dois.
 * Deitado, fica sobre as laterais; em pé, embaixo da imagem.
 */
final class Toque extends View {
    /** Os números dos botões na libretro */
    static final int B = 0, Y = 1, SELECT = 2, START = 3, CIMA = 4, BAIXO = 5, ESQ = 6, DIR = 7, A = 8, X = 9, L = 10, R = 11;
    static final int MENU = 30, RAPIDO = 29;

    /** Os botões de um console. Os `redondos` primeiros são os de ação, que se apertam em dupla; os dois últimos são sempre o menu e o avanço rápido */
    static final class Desenho {
        final int[] ordem, cores; final String[] nomes; final int redondos; final boolean bastao; final String fala;
        Desenho(String fala, int redondos, boolean bastao, int[] ordem, String[] nomes, int[] cores) { this.fala = fala; this.redondos = redondos; this.bastao = bastao; this.ordem = ordem; this.nomes = nomes; this.cores = cores; }
    }
    /** As cores dos botões do console de cá e do Japão, por dentro do contorno */
    static final Desenho SNES = new Desenho("Botões do Super Nintendo", 4, false, new int[] {A, B, X, Y, L, R, SELECT, START, MENU, RAPIDO}, new String[] {"A", "B", "X", "Y", "L", "R", "Select", "Start", "", ""},
            new int[] {0xFFE0525C, 0xFFE8C04A, 0xFF4F7FE8, 0xFF4DB072, 0, 0, 0, 0, 0, 0});
    static final Desenho N64 = new Desenho("Botões do Nintendo 64", 6, true, new int[] {JogoN64.A, JogoN64.B, JogoN64.C_CIMA, JogoN64.C_BAIXO, JogoN64.C_ESQ, JogoN64.C_DIR, JogoN64.L, JogoN64.R, JogoN64.Z, START, MENU, RAPIDO},
            new String[] {"A", "B", "▲", "▼", "◀", "▶", "L", "R", "Z", "Start", "", ""},
            new int[] {0xFF3F7BEA, 0xFF3FA866, 0xFFE8C04A, 0xFFE8C04A, 0xFFE8C04A, 0xFFE8C04A, 0, 0, 0, 0xFFD8434E, 0, 0});

    static final Desenho PSP = new Desenho("Botões do PSP", 4, true, new int[] {A, B, X, Y, L, R, SELECT, START, MENU, RAPIDO}, new String[] {"○", "✕", "△", "□", "L", "R", "Select", "Start", "", ""},
            new int[] {0xFFE0525C, 0xFF5E8BEA, 0xFF3FB08A, 0xFFD27BBE, 0, 0, 0, 0, 0, 0});

    interface Bastao { void anda(float x, float y); }
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), t = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Desenho g; private final int n, menuI, rapidoI;
    private final RectF[] onde;
    private final RectF cruz = new RectF(), bola = new RectF();
    private Bastao bastao; private int dedo = -1; private float bx, by;
    private final Path seta = new Path();
    private final IntConsumer mudou; private final Runnable menu; private final java.util.function.Consumer<Boolean> rapido;
    private int bits;
    private boolean acelerando;
    float tamanho = 1, forca = .45f; boolean vibra = true;
    private int margemE, margemD, margemC, margemB;

    Toque(Context c, Desenho g, IntConsumer mudou, Runnable menu, java.util.function.Consumer<Boolean> rapido) {
        super(c);
        this.mudou = mudou; this.menu = menu; this.rapido = rapido;
        this.g = g; n = g.ordem.length; menuI = n - 2; rapidoI = n - 1; onde = new RectF[n];
        for (int i = 0; i < n; i++) onde[i] = new RectF();
        t.setTextAlign(Paint.Align.CENTER);
        t.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        setHapticFeedbackEnabled(true);
        setContentDescription(g.fala);
    }
    void bastao(Bastao b) { bastao = b; }

    void margens(int e, int c, int d, int b) { margemE = e; margemC = c; margemD = d; margemB = b; arruma(); }
    void acelerando(boolean on) { acelerando = on; invalidate(); }

    void arruma() {
        float d = getResources().getDisplayMetrics().density, w = getWidth(), h = getHeight();
        if (w == 0) return;
        if (g.bastao) { if (g == PSP) arrumaPsp(d, w, h); else arruma64(d, w, h); return; }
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
    private void arruma64(float d, float w, float h) {
        boolean pe = h > w;
        float u = Math.min(d * 58 * tamanho, Math.min(w, h) * (pe ? .15f : .18f) * tamanho);
        float esq = Math.max(margemE, d * 14) + (pe ? 0 : d * 6), dir = w - Math.max(margemD, d * 14) - (pe ? 0 : d * 6), base = h - Math.max(margemB, d * 14), topo = Math.max(margemC, d * 10) + d * 4;
        float rb = u * 1.3f, rc = u * .95f, ow = u * 1.5f, oh = u * .68f;
        float by = pe ? Math.min(base - rb - u * 1.1f, h * .8f) : base - rb - d * 4;
        bola.set(esq, by - rb, esq + rb * 2, by + rb);
        float cy = pe ? by - rb - rc - u * .35f : by - rb - rc - u * .15f;
        cruz.set(esq + rb - rc, cy - rc, esq + rb + rc, cy + rc);
        // os C em cima, A e B embaixo
        float cu = u * .72f, cx = dir - cu * 1.5f, ccy = pe ? cy : Math.max(topo + oh + cu * 1.75f, cy);
        poe(2, cx, ccy - cu, cu * .47f); poe(3, cx, ccy + cu, cu * .47f); poe(4, cx - cu, ccy, cu * .47f); poe(5, cx + cu, ccy, cu * .47f);
        poe(0, dir - u * 1.05f, by + rb - u * .75f, u * .58f); poe(1, dir - u * 2.1f, by - u * .05f, u * .52f);
        float oy = pe ? cruz.top - oh - u * .45f : topo;
        onde[6].set(esq, oy, esq + ow, oy + oh); onde[7].set(dir - ow, oy, dir, oy + oh);
        onde[8].set(esq + ow + d * 8, oy, esq + ow * 2 + d * 8, oy + oh);
        float mw = u * 1.2f, mh = u * .52f, meio = w / 2;
        onde[9].set(meio - mw / 2, base - mh, meio + mw / 2, base);
        float q = d * 40, my = pe ? oy : Math.max(margemC, d * 10);
        float mx = pe ? (onde[8].right + onde[7].left) / 2 : meio;
        onde[menuI].set(mx - q - d * 6, my, mx - d * 6, my + q);
        onde[rapidoI].set(mx + d * 6, my, mx + q + d * 6, my + q);
        invalidate();
    }
    /** Direcional em cima e analógico embaixo, à esquerda, como no console; os de ação à direita, e L e R nos cantos do alto */
    private void arrumaPsp(float d, float w, float h) {
        boolean pe = h > w;
        float u = Math.min(d * 60 * tamanho, Math.min(w, h) * (pe ? .15f : .185f) * tamanho);
        float esq = Math.max(margemE, d * 14) + (pe ? 0 : d * 6), dir = w - Math.max(margemD, d * 14) - (pe ? 0 : d * 6), base = h - Math.max(margemB, d * 14), topo = Math.max(margemC, d * 10) + d * 4;
        float ow = u * 1.7f, oh = u * .68f, rc = u * 1.22f, rb = u * .92f, mh = u * .5f;
        float by = pe ? base - mh - u * .45f - rb : base - rb, cy = Math.max(pe ? 0 : topo + oh + u * .3f + rc, by - rb - rc - u * .12f);
        bola.set(esq + rc * 2 - rb * 1.3f, by - rb, esq + rc * 2 + rb * .7f, by + rb);
        cruz.set(esq, cy - rc, esq + rc * 2, cy + rc);
        float ab = u * .98f, ax = dir - ab - u * .5f, ay = pe ? (cy + by) / 2 : Math.min(base - ab - u * .5f, h * .62f);
        poe(0, ax + ab, ay, u * .5f); poe(1, ax, ay + ab, u * .5f); poe(2, ax, ay - ab, u * .5f); poe(3, ax - ab, ay, u * .5f);
        float oy = pe ? cruz.top - oh - u * .45f : topo;
        onde[4].set(esq, oy, esq + ow, oy + oh); onde[5].set(dir - ow, oy, dir, oy + oh);
        float mw = u * 1.15f, meio = w / 2;
        onde[6].set(meio - mw - d * 10, base - mh, meio - d * 10, base); onde[7].set(meio + d * 10, base - mh, meio + mw + d * 10, base);
        float q = d * 40, my = pe ? oy : Math.max(margemC, d * 10);
        onde[menuI].set(meio - q - d * 8, my, meio - d * 8, my + q); onde[rapidoI].set(meio + d * 8, my, meio + q + d * 8, my + q);
        invalidate();
    }
    private void poe(int i, float x, float y, float r) { onde[i].set(x - r, y - r, x + r, y + r); }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { arruma(); }

    @Override protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        int cheio = Math.round(255 * Math.min(1, forca + .25f)), leve = Math.round(255 * forca * .42f);
        p.setStrokeWidth(d * 1.6f);
        // direcional
        float x = cruz.centerX(), y = cruz.centerY(), r = cruz.width() / 2, w = r * .34f;
        p.setStyle(Paint.Style.FILL); p.setColor(cor(0x0C1830, leve)); c.drawCircle(x, y, r, p);
        p.setStyle(Paint.Style.STROKE); p.setColor(cor(0xBFDCFF, leve + 20)); c.drawCircle(x, y, r, p);
        int[] lados = {CIMA, DIR, BAIXO, ESQ};
        for (int i = 0; i < 4; i++) {
            boolean on = (bits >> lados[i] & 1) != 0;
            c.save(); c.rotate(90 * i, x, y);
            seta.reset(); seta.moveTo(x, y - r * .86f); seta.lineTo(x + w, y - r * .5f); seta.lineTo(x - w, y - r * .5f); seta.close();
            p.setStyle(Paint.Style.FILL); p.setColor(on ? cor(0x5CE1FF, 255) : cor(0xEAF4FF, cheio)); c.drawPath(seta, p);
            c.restore();
        }
        if (g.bastao) {
            float ox = bola.centerX(), oy = bola.centerY(), or = bola.width() / 2;
            p.setStyle(Paint.Style.FILL); p.setColor(cor(0x0C1830, leve)); c.drawCircle(ox, oy, or, p);
            p.setStyle(Paint.Style.STROKE); p.setColor(cor(0xBFDCFF, leve + 20)); c.drawCircle(ox, oy, or, p);
            p.setStyle(Paint.Style.FILL); p.setColor(dedo >= 0 ? cor(0x5CE1FF, 200) : cor(0xEAF4FF, leve + 60)); c.drawCircle(ox + bx * or * .62f, oy + by * or * .62f, or * .42f, p);
        }
        int[] CORES = g.cores;
        for (int i = 0; i < n; i++) {
            RectF o = onde[i];
            boolean on = i < menuI ? (bits >> g.ordem[i] & 1) != 0 : i == rapidoI && acelerando;
            float canto = i < g.redondos ? o.width() / 2 : o.height() / 2;
            p.setStyle(Paint.Style.FILL);
            p.setColor(on ? cor(CORES[i] == 0 ? 0x5CE1FF : CORES[i], 220) : cor(CORES[i] == 0 ? 0x0C1830 : CORES[i], leve + (CORES[i] == 0 ? 0 : 12)));
            c.drawRoundRect(o, canto, canto, p);
            p.setStyle(Paint.Style.STROKE); p.setColor(cor(0xEAF4FF, on ? 255 : leve + 40)); c.drawRoundRect(o, canto, canto, p);
            if (i < menuI) {
                t.setTextSize(i < g.redondos ? o.height() * .42f : o.height() * (g.nomes[i].length() < 2 ? .5f : .44f));
                t.setColor(cor(0xF4F9FF, on ? 255 : cheio));
                c.drawText(g.nomes[i], o.centerX(), o.centerY() - (t.ascent() + t.descent()) / 2, t);
            } else if (i == menuI) {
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
        int acao = e.getActionMasked(), b = 0, qual = e.getActionIndex();
        if (acao == MotionEvent.ACTION_DOWN || acao == MotionEvent.ACTION_POINTER_DOWN) {
            float x = e.getX(qual), y = e.getY(qual);
            if (dentro(onde[menuI], x, y, 4)) { solta(); menu.run(); return true; }
            if (dentro(onde[rapidoI], x, y, 4)) { acelerando = !acelerando; rapido.accept(acelerando); treme(); invalidate(); }
            if (g.bastao && dedo < 0 && perto(bola, x, y, 1.35f)) { dedo = e.getPointerId(qual); treme(); }
        }
        boolean acabou = acao == MotionEvent.ACTION_UP || acao == MotionEvent.ACTION_CANCEL;
        if (dedo >= 0 && (acabou || acao == MotionEvent.ACTION_POINTER_UP && e.getPointerId(qual) == dedo)) { dedo = -1; anda(0, 0); }
        if (!acabou) for (int i = 0; i < e.getPointerCount(); i++) {
            if (acao == MotionEvent.ACTION_POINTER_UP && i == qual) continue;
            if (e.getPointerId(i) == dedo) {
                float r = bola.width() / 2 * .8f, x = (e.getX(i) - bola.centerX()) / r, y = (e.getY(i) - bola.centerY()) / r, q = (float) Math.hypot(x, y);
                if (q > 1) { x /= q; y /= q; }
                anda(q < .08f ? 0 : x, q < .08f ? 0 : y);
            } else b |= em(e.getX(i), e.getY(i));
        }
        if (b != bits) { if ((b & ~bits) != 0) treme(); bits = b; mudou.accept(b); invalidate(); }
        return true;
    }
    private void anda(float x, float y) { if (x == bx && y == by) return; bx = x; by = y; if (bastao != null) bastao.anda(x, y); invalidate(); }

    private void treme() { if (vibra) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); }
    void solta() { dedo = -1; anda(0, 0); if (bits != 0) { bits = 0; mudou.accept(0); invalidate(); } }

    private static boolean perto(RectF o, float x, float y, float k) { float dx = x - o.centerX(), dy = y - o.centerY(), r = o.width() / 2 * k; return dx * dx + dy * dy < r * r; }

    private int em(float x, float y) {
        float dx = x - cruz.centerX(), dy = y - cruz.centerY(), r = cruz.width() / 2, q = dx * dx + dy * dy;
        if (q < r * r * (g.bastao ? 1.1f : 1.7f)) {                     // um pouco além do desenho, para o polegar que escorrega
            if (q < r * r * .045f) return 0;
            int o = (int) Math.floor((Math.toDegrees(Math.atan2(dy, dx)) + 360 + 22.5) / 45) % 8;
            int[] s = {1 << DIR, 1 << DIR | 1 << BAIXO, 1 << BAIXO, 1 << BAIXO | 1 << ESQ, 1 << ESQ, 1 << ESQ | 1 << CIMA, 1 << CIMA, 1 << CIMA | 1 << DIR};
            return s[o];
        }
        int b = 0;
        for (int i = 0; i < g.redondos; i++) if (perto(onde[i], x, y, 1.36f)) b |= 1 << g.ordem[i];
        if (b != 0) return b;
        for (int i = g.redondos; i < menuI; i++) if (dentro(onde[i], x, y, 8)) return 1 << g.ordem[i];
        return 0;
    }
    private boolean dentro(RectF o, float x, float y, int folgaDp) { float f = folgaDp * getResources().getDisplayMetrics().density; return x > o.left - f && x < o.right + f && y > o.top - f && y < o.bottom + f; }
}
