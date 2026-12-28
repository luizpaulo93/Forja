// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peanuts.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

/**
 * A forja de uma montagem: apagada no começo, o fogo cresce com o andamento real e fica toda acesa ao completar. Parada ou com erro, o fogo apaga.
 * Dez quadros por segundo, para não tirar força da montagem; com as animações do Android reduzidas, só redesenha quando o andamento muda.
 */
public final class Fogo extends View {
    private static final long PASSO_MS = 100;
    private final PeanutArt arte = new PeanutArt();
    private float quer, mostra;
    private boolean vivo;
    private final Runnable passo = this::anda;

    public Fogo(Context c) {
        super(c);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);   // o andamento está escrito ao lado
    }

    /** O andamento, de 0 a 100; parou: o fogo apaga */
    public void andamento(int porcento, boolean parou) {
        quer = parou ? 0 : Math.max(0, Math.min(100, porcento)) / 100f;
        if (!move()) { mostra = quer; invalidate(); }
        else if (!vivo && isAttachedToWindow()) { vivo = true; post(passo); }
    }

    private static boolean move() { return Motion.on() && ValueAnimator.areAnimatorsEnabled(); }

    private void anda() {
        if (!isAttachedToWindow() || !move()) { vivo = false; mostra = quer; invalidate(); return; }
        mostra += (quer - mostra) * 0.15f;
        if (Math.abs(quer - mostra) < 0.004f) mostra = quer;
        if (isShown()) invalidate();
        if (mostra == 0 && quer == 0) { vivo = false; return; }   // apagada: nada se mexe
        postDelayed(passo, PASSO_MS);
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); mostra = quer; if (move() && quer > 0) { vivo = true; post(passo); } }
    @Override protected void onDetachedFromWindow() { removeCallbacks(passo); vivo = false; super.onDetachedFromWindow(); }

    @Override protected void onDraw(Canvas c) { desenha(c, arte, getWidth(), getHeight(), mostra); }

    private static void desenha(Canvas c, PeanutArt arte, int w, int h, float p) {
        float s = Math.min(w, h) / 92f;   // o desenho vai de 10 a 94 na altura
        c.save();
        c.translate(w / 2f - 54 * s, h / 2f - 50 * s);
        c.scale(s, s);
        arte.draw(c, Math.min(1f, p / 0.4f), Math.max(0f, (p - 0.4f) / 0.6f), 0, 255);
        c.restore();
    }

    private static Bitmap guardada;
    private static int guardadaEm = -1;

    /** A forja parada, para a notificação: um desenho novo a cada cinco por cento */
    public static synchronized Bitmap desenho(Context c, int porcento, boolean parou) {
        int p = parou ? 0 : Math.max(0, Math.min(100, porcento)) / 5 * 5;
        if (guardada != null && guardadaEm == p) return guardada;
        int px = PUi.dp(c, 64);
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        desenha(new Canvas(b), new PeanutArt(), px, px, p / 100f);
        guardada = b; guardadaEm = p;
        return b;
    }
}
