// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.celular;

import static app.forja.core.celular.Recado.*;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Os botões na tela do celular, grandes e no lugar em que ficam no Wii Remote, para o polegar os achar sem olhar. Aceita vários dedos */
final class Botoes extends View {
    interface Aperta { void aperta(int botoes, float x, float y); }
    private static final class Um {
        final String nome; final int bit; final RectF r; final boolean redondo;
        Um(String nome, int bit, RectF r, boolean redondo) { this.nome = nome; this.bit = bit; this.r = r; this.redondo = redondo; }
    }
    private final Aperta aperta;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Um> l = new ArrayList<>();
    private int desenho = -1, apertados, teclas;
    private float ax, ay, raio, x, y;
    private int dedo = -1;

    Botoes(Context c, Aperta a) { super(c); aperta = a; setContentDescription("Botões do controle"); }

    void desenho(int d) { if (d == desenho) return; desenho = d; arruma(); }
    /** As teclas de volume: o B, que fica atrás do Wii Remote */
    void tecla(int bit, boolean baixo) { int t = baixo ? teclas | bit : teclas & ~bit; if (t == teclas) return; teclas = t; diz(); }
    void solta() { teclas = 0; apertados = 0; dedo = -1; x = y = 0; diz(); }

    private float d(float v) { return v * getResources().getDisplayMetrics().density; }
    private void bola(String n, int bit, float cx, float cy, float r) { l.add(new Um(n, bit, new RectF(cx - r, cy - r, cx + r, cy + r), true)); }
    private void barra(String n, int bit, float x0, float y0, float x1, float y1) { l.add(new Um(n, bit, new RectF(x0, y0, x1, y1), false)); }
    private void cruz(float cx, float cy, float k) {
        barra("▲", CIMA, cx - k, cy - 3 * k, cx + k, cy - k); barra("▼", BAIXO, cx - k, cy + k, cx + k, cy + 3 * k);
        barra("◀", ESQUERDA, cx - 3 * k, cy - k, cx - k, cy + k); barra("▶", DIREITA, cx + k, cy - k, cx + 3 * k, cy + k);
    }
    @Override protected void onSizeChanged(int w, int h, int a, int b) { arruma(); }

    private void arruma() {
        l.clear(); raio = 0;
        float w = getWidth(), h = getHeight(), m = w / 2, g = d(14);
        if (w == 0 || desenho < 0) return;
        if (desenho == SWITCH) {
            barra("L", C, g, h * .02f, m - g / 2, h * .11f); barra("R", app.forja.core.celular.Recado.Z, m + g / 2, h * .02f, w - g, h * .11f);
            ax = m; ay = h * .27f; raio = Math.min(w * .22f, h * .12f);
            bola("−", MENOS, w * .14f, h * .45f, d(26)); bola("Centro", CENTRALIZA, m, h * .45f, d(30)); bola("+", MAIS, w * .86f, h * .45f, d(26));
            float r = Math.min(w * .14f, h * .075f), cy = h * .7f, k = r * 1.75f;
            bola("X", UM, m, cy - k, r); bola("Y", DOIS, m - k, cy, r); bola("A", A, m + k, cy, r); bola("B", B, m, cy + k, r);
        } else if (desenho == WII_NUNCHUK) {
            ax = w * .3f; ay = h * .14f; raio = Math.min(w * .22f, h * .11f);
            bola("C", C, w * .76f, h * .07f, d(32)); barra("Z", app.forja.core.celular.Recado.Z, w * .58f, h * .15f, w - g, h * .25f);
            cruz(w * .27f, h * .42f, Math.min(w * .08f, h * .04f));
            bola("A", A, w * .74f, h * .42f, Math.min(w * .19f, h * .1f));
            bola("−", MENOS, w * .2f, h * .6f, d(24)); bola("Home", CASA, m, h * .6f, d(26)); bola("+", MAIS, w * .8f, h * .6f, d(24));
            barra("B", B, g, h * .68f, w - g, h * .82f);
            bola("1", UM, w * .2f, h * .92f, d(28)); bola("Centro", CENTRALIZA, m, h * .92f, d(30)); bola("2", DOIS, w * .8f, h * .92f, d(28));
        } else {
            cruz(m, h * .14f, Math.min(w * .1f, h * .043f));
            bola("A", A, m, h * .4f, Math.min(w * .23f, h * .115f));
            bola("−", MENOS, w * .2f, h * .59f, d(26)); bola("Home", CASA, m, h * .59f, d(28)); bola("+", MAIS, w * .8f, h * .59f, d(26));
            barra("B", B, g, h * .68f, w - g, h * .82f);
            bola("1", UM, w * .2f, h * .92f, d(30)); bola("Centro", CENTRALIZA, m, h * .92f, d(30)); bola("2", DOIS, w * .8f, h * .92f, d(30));
        }
        invalidate();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int q = e.getActionMasked(), antes = apertados, b = 0;
        boolean fim = q == MotionEvent.ACTION_UP || q == MotionEvent.ACTION_CANCEL;
        int sai = q == MotionEvent.ACTION_POINTER_UP ? e.getActionIndex() : -1;
        if (raio > 0 && (q == MotionEvent.ACTION_DOWN || q == MotionEvent.ACTION_POINTER_DOWN) && dedo < 0 && Math.hypot(e.getX(e.getActionIndex()) - ax, e.getY(e.getActionIndex()) - ay) < raio * 1.4) dedo = e.getPointerId(e.getActionIndex());
        if (fim || sai >= 0 && e.getPointerId(sai) == dedo) { dedo = -1; x = y = 0; }
        for (int i = 0; i < e.getPointerCount() && !fim; i++) {
            if (i == sai) continue;
            float tx = e.getX(i), ty = e.getY(i);
            if (e.getPointerId(i) == dedo) {
                float vx = (tx - ax) / raio, vy = (ay - ty) / raio, n = (float) Math.hypot(vx, vy);
                x = n > 1 ? vx / n : vx; y = n > 1 ? vy / n : vy;
                continue;
            }
            // o polegar não acerta o meio: vale também um pouco em volta
            Um perto = null; float falta = d(14);
            for (Um u : l) {
                float f = u.redondo ? (float) Math.hypot(tx - u.r.centerX(), ty - u.r.centerY()) - u.r.width() / 2 : (float) Math.hypot(Math.max(0, Math.max(u.r.left - tx, tx - u.r.right)), Math.max(0, Math.max(u.r.top - ty, ty - u.r.bottom)));
                if (f < falta) { falta = f; perto = u; }
            }
            if (perto != null) b |= perto.bit;
        }
        apertados = b;
        if ((b & ~antes) != 0) performHapticFeedback(Build.VERSION.SDK_INT >= 27 ? HapticFeedbackConstants.KEYBOARD_PRESS : HapticFeedbackConstants.KEYBOARD_TAP);
        diz();
        return true;
    }
    private void diz() { aperta.aperta(apertados | teclas, x, y); invalidate(); }

    @Override protected void onDraw(Canvas c) {
        p.setTextAlign(Paint.Align.CENTER);
        int a = apertados | teclas;
        for (Um u : l) {
            boolean sim = (a & u.bit) != 0;
            p.setStyle(Paint.Style.FILL); p.setColor(sim ? 0xFF2E9BFF : 0xFF16293F);
            float k = d(16);
            if (u.redondo) c.drawOval(u.r, p); else c.drawRoundRect(u.r, k, k, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(d(1.5f)); p.setColor(sim ? 0xFF9ED2FF : 0xFF2C4D70);
            if (u.redondo) c.drawOval(u.r, p); else c.drawRoundRect(u.r, k, k, p);
            p.setStyle(Paint.Style.FILL); p.setColor(sim ? 0xFF07121F : 0xFFEAF4FF);
            p.setTextSize(u.nome.length() > 2 ? d(13) : Math.min(d(30), u.r.height() * .42f));
            c.drawText(u.nome, u.r.centerX(), u.r.centerY() - (p.ascent() + p.descent()) / 2, p);
        }
        if (raio == 0) return;
        p.setColor(0xFF101E30); c.drawCircle(ax, ay, raio, p);
        p.setStyle(Paint.Style.STROKE); p.setColor(0xFF2C4D70); c.drawCircle(ax, ay, raio, p);
        p.setStyle(Paint.Style.FILL); p.setColor(dedo >= 0 ? 0xFF2E9BFF : 0xFF2C4D70); c.drawCircle(ax + x * raio * .6f, ay - y * raio * .6f, raio * .45f, p);
    }
}
