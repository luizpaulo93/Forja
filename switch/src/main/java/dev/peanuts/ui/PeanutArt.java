// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peanuts.ui;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;

/**
 * A forja: uma bacia de ferro com brasas, e o fogo que cresce com o andamento. Desenho do Forja, em 108 unidades; quem chama põe a escala.
 * As telas de espera dizem o andamento em duas partes (crackT, de 0 a 1, e depois swing, de 0 a 1), que aqui viram o tamanho do fogo.
 */
final class PeanutArt {
    private final Paint tinta = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path bacia = new Path(), chama = new Path();
    private static final float[][] FAISCAS = {{40, 0.0f}, {50, 0.37f}, {58, 0.71f}, {66, 0.18f}, {47, 0.55f}, {61, 0.9f}};

    PeanutArt() {
        bacia.moveTo(22, 62); bacia.lineTo(86, 62); bacia.cubicTo(85, 73, 78, 80, 66, 81); bacia.lineTo(64, 87); bacia.lineTo(74, 93); bacia.lineTo(34, 93); bacia.lineTo(44, 87);
        bacia.lineTo(42, 81); bacia.cubicTo(30, 80, 23, 73, 22, 62); bacia.close();
    }

    void draw(Canvas c, float crackT, float swing, float deg, int alpha) { draw(c, crackT, swing, deg, alpha, 0, 0, 0); }

    /** apaga: 0 acesa, 1 apagada por inteiro (o fim da primeira abertura) */
    void draw(Canvas c, float crackT, float swing, float deg, int alpha, float apaga, float topo, float pe) {
        float fogo = Math.max(0f, Math.min(1f, crackT * 0.4f + swing * 0.6f));
        float some = Math.max(0f, 1 - apaga);
        if (some <= 0) return;
        int a = Math.max(0, Math.min(255, Math.round(alpha * some)));
        int camada = a < 255 ? c.saveLayerAlpha(0, 0, 108, 108, a) : -1;
        double t = SystemClock.uptimeMillis() / 1000.0;
        float vivo = (float) (0.94 + 0.06 * Math.sin(t * 7) + 0.03 * Math.sin(t * 13.3));
        if (fogo > 0.02f) {
            float alto = (8 + 42 * fogo) * vivo, largo = 9 + 14 * fogo, vento = (float) Math.sin(t * 2.6) * 3 * fogo;
            if (fogo > 0.35f) {   // as chamas dos lados chegam depois
                float l = (fogo - 0.35f) / 0.65f;
                chama(c, 54 - 13 * l, 64, largo * 0.55f, alto * 0.62f * (float) (0.92 + 0.08 * Math.sin(t * 9 + 1)), -vento, 0xFFE24A17);
                chama(c, 54 + 13 * l, 64, largo * 0.55f, alto * 0.68f * (float) (0.92 + 0.08 * Math.sin(t * 8 + 2)), vento, 0xFFE24A17);
            }
            chama(c, 54, 65, largo, alto, vento, 0xFFF2611F);
            chama(c, 54, 65, largo * 0.68f, alto * 0.72f, vento * 0.8f, 0xFFFF9433);
            chama(c, 54, 65, largo * 0.38f, alto * 0.42f, vento * 0.5f, 0xFFFFE0A0);
            if (fogo > 0.5f) for (float[] f : FAISCAS) {   // faíscas que sobem e somem
                float v = (float) ((t * 0.55 + f[1]) % 1.0);
                tinta.setColor(0xFFFFB85C); tinta.setAlpha((int) (255 * (1 - v) * (fogo - 0.5f) * 2));
                c.drawCircle(f[0] + (float) Math.sin(t * 3 + f[1] * 9) * 3, 52 - 40 * v, 1.5f * (1 - v * 0.5f), tinta);
            }
        }
        for (int i = 0; i < 6; i++) {   // as brasas: cinza de início, acesas com o fogo
            float brilho = Math.min(1f, fogo * 1.6f + (fogo > 0 ? 0.12f : 0)) * (float) (0.85 + 0.15 * Math.sin(t * 3 + i * 1.7));
            tinta.setColor(mistura(0xFF4A5566, i % 2 == 0 ? 0xFFFF7A2F : 0xFFFFA04D, brilho));
            c.drawOval(27 + i * 9.2f, 57.5f - (i % 3), 38 + i * 9.2f, 66, tinta);
        }
        tinta.setColor(0xFF56667C); c.drawPath(bacia, tinta);
        tinta.setColor(0xFF7C8EA6); c.drawRoundRect(19, 60, 89, 66, 3, 3, tinta);
        tinta.setColor(mistura(0xFF3A4658, 0xFFFF7A2F, fogo * 0.55f)); c.drawRoundRect(40, 71, 68, 74, 1.5f, 1.5f, tinta);   // a fenda, com o calor de dentro
        if (camada >= 0) c.restoreToCount(camada);
    }

    private void chama(Canvas c, float x, float pe, float largo, float alto, float vento, int cor) {
        chama.rewind();
        chama.moveTo(x + vento, pe - alto);
        chama.cubicTo(x + largo * 0.25f + vento * 0.6f, pe - alto * 0.68f, x + largo, pe - alto * 0.55f, x + largo, pe - alto * 0.22f);
        chama.cubicTo(x + largo, pe, x + largo * 0.5f, pe + 2, x, pe + 2);
        chama.cubicTo(x - largo * 0.5f, pe + 2, x - largo, pe, x - largo, pe - alto * 0.24f);
        chama.cubicTo(x - largo, pe - alto * 0.46f, x - largo * 0.55f + vento * 0.4f, pe - alto * 0.56f, x - largo * 0.42f + vento * 0.5f, pe - alto * 0.74f);
        chama.cubicTo(x - largo * 0.3f, pe - alto * 0.62f, x - largo * 0.12f, pe - alto * 0.72f, x + vento, pe - alto);
        chama.close();
        tinta.setColor(cor);
        c.drawPath(chama, tinta);
    }

    private static int mistura(int de, int para, float q) {
        q = Math.max(0f, Math.min(1f, q));
        int r = 0;
        for (int k = 0; k <= 24; k += 8) { int x = de >>> k & 255, y = para >>> k & 255; r |= Math.round(x + (y - x) * q) << k; }
        return r;
    }
}
