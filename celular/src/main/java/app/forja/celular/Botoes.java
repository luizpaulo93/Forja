// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.celular;

import static app.forja.core.celular.Recado.*;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Os botões na tela do celular, grandes e no lugar em que ficam no Wii Remote, para o polegar os achar sem olhar. Aceita vários dedos. Cada pessoa arruma os seus: no ajuste,
 * um dedo leva um botão para outro lugar e dois mudam o tamanho, e o que ela escolheu fica guardado neste celular, à parte para cada desenho.
 */
final class Botoes extends View {
    interface Aperta { void aperta(int botoes, float x, float y); }
    private static final int ALAVANCA = 1 << 30, CRUZ = CIMA | BAIXO | ESQUERDA | DIREITA;
    private static final float MENOR = .6f, MAIOR = 1.8f;

    /** Um botão, com o lugar dele dentro da peça */
    private static final class Um {
        final String nome; final int bit; final RectF base, r = new RectF(); final boolean redondo;
        Um(String nome, int bit, RectF base, boolean redondo) { this.nome = nome; this.bit = bit; this.base = base; this.redondo = redondo; }
    }
    /** O que se arruma junto: um botão, as quatro setas ou o direcional */
    private static final class Peca {
        final int chave; final List<Um> um = new ArrayList<>();
        final RectF base = new RectF(), r = new RectF();   // em volta do centro; e onde está na tela
        float x0, y0, x, y, tamanho = 1;
        Peca(int chave, float x, float y) { this.chave = chave; x0 = this.x = x; y0 = this.y = y; }
    }
    private final Aperta aperta;
    private final SharedPreferences guardado;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Peca> l = new ArrayList<>();
    private Peca alavanca, escolhida;
    private int desenho = -1, apertados, teclas;
    private float x, y;
    private int dedo = -1;
    private boolean ajusta;
    private float antesX, antesY, abertura, tamanhoAntes;

    Botoes(Context c, Aperta a) { super(c); aperta = a; guardado = c.getSharedPreferences("botoes", Context.MODE_PRIVATE); setContentDescription("Botões do controle"); }

    /** O jogo pode trocar o desenho a qualquer hora, quando o Nunchuk entra ou sai: o ajuste em andamento fica guardado no desenho dele */
    void desenho(int d) { if (d == desenho) return; if (ajusta) guarda(); desenho = d; arruma(); }
    /** As teclas de volume: o B, que fica atrás do Wii Remote */
    void tecla(int bit, boolean baixo) { int t = baixo && !ajusta ? teclas | bit : teclas & ~bit; if (t == teclas) return; teclas = t; diz(); }
    void solta() { teclas = 0; apertados = 0; dedo = -1; x = y = 0; diz(); }

    // ---- Os desenhos de fábrica ----

    private float d(float v) { return v * getResources().getDisplayMetrics().density; }
    private Peca peca(int chave, float cx, float cy) { Peca q = new Peca(chave, cx, cy); l.add(q); return q; }
    private static void poe(Peca q, Um u) { q.um.add(u); q.base.union(u.base); }
    private void bola(String n, int bit, float cx, float cy, float r) { poe(peca(bit, cx, cy), new Um(n, bit, new RectF(-r, -r, r, r), true)); }
    private void barra(String n, int bit, float x0, float y0, float x1, float y1) { float w = (x1 - x0) / 2, h = (y1 - y0) / 2; poe(peca(bit, x0 + w, y0 + h), new Um(n, bit, new RectF(-w, -h, w, h), false)); }
    private void cruz(float cx, float cy, float k) {
        Peca q = peca(CRUZ, cx, cy);
        poe(q, new Um("▲", CIMA, new RectF(-k, -3 * k, k, -k), false)); poe(q, new Um("▼", BAIXO, new RectF(-k, k, k, 3 * k), false));
        poe(q, new Um("◀", ESQUERDA, new RectF(-3 * k, -k, -k, k), false)); poe(q, new Um("▶", DIREITA, new RectF(k, -k, 3 * k, k), false));
    }
    private void alavanca(float cx, float cy, float r) { alavanca = peca(ALAVANCA, cx, cy); alavanca.base.set(-r, -r, r, r); }
    @Override protected void onSizeChanged(int w, int h, int a, int b) { arruma(); }

    private void arruma() {
        l.clear(); alavanca = escolhida = null;
        float w = getWidth(), h = getHeight(), m = w / 2, g = d(14);
        if (w == 0 || h == 0 || desenho < 0) return;
        if (desenho == SWITCH) {
            // de cima para baixo, como num Joy-Con destacado: os ombros, o + , as quatro letras e o direcional, que fica no polegar e anda nos menus
            float t = (w - 5 * g) / 4;
            barra("ZL", ZL, g, h * .01f, g + t, h * .085f); barra("L", C, 2 * g + t, h * .01f, 2 * g + 2 * t, h * .085f);
            barra("R", app.forja.core.celular.Recado.Z, 3 * g + 2 * t, h * .01f, 3 * g + 3 * t, h * .085f); barra("ZR", ZR, 4 * g + 3 * t, h * .01f, w - g, h * .085f);
            bola("−", MENOS, w * .13f, h * .16f, d(25)); bola("+", MAIS, w * .87f, h * .16f, d(25));
            alavanca(m, h * .78f, Math.min(w * .32f, h * .17f)); bola("Clique", CLIQUE, w * .89f, h * .95f, d(25));
            float r = Math.min(w * .13f, h * .07f), cy = h * .36f, k = r * 1.75f;
            bola("X", UM, m, cy - k, r); bola("Y", DOIS, m - k, cy, r); bola("A", A, m + k, cy, r); bola("B", B, m, cy + k, r);
        } else if (desenho == WII_NUNCHUK) {
            alavanca(w * .3f, h * .14f, Math.min(w * .22f, h * .11f));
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
        le();
        for (Peca q : l) assenta(q);
        invalidate();
    }

    // ---- A arrumação da pessoa ----

    private String nome() { return "desenho " + desenho; }
    /** chave:x:y:tamanho de cada peça mudada, com o lugar em partes da tela: vale também se a tela mudar de altura */
    private void le() {
        for (String s : guardado.getString(nome(), "").split(";")) {
            String[] c = s.split(":");
            if (c.length != 4) continue;
            try {
                int k = Integer.parseInt(c[0]); float fx = Float.parseFloat(c[1]), fy = Float.parseFloat(c[2]), t = Float.parseFloat(c[3]);
                if (Float.isNaN(fx + fy + t)) continue;
                for (Peca q : l) if (q.chave == k) { q.x = fx * getWidth(); q.y = fy * getHeight(); q.tamanho = Math.max(MENOR, Math.min(MAIOR, t)); }
            } catch (NumberFormatException e) { /* uma linha estragada: a peça fica no lugar de fábrica */ }
        }
    }
    private void guarda() {
        if (getWidth() == 0 || getHeight() == 0) return;
        StringBuilder s = new StringBuilder();
        for (Peca q : l) if (Math.abs(q.x - q.x0) > .5f || Math.abs(q.y - q.y0) > .5f || q.tamanho != 1) s.append(String.format(Locale.ROOT, "%d:%.4f:%.4f:%.3f;", q.chave, q.x / getWidth(), q.y / getHeight(), q.tamanho));
        guardado.edit().putString(nome(), s.toString()).apply();
    }
    /** Nenhum botão sai da tela, nem em parte */
    private void assenta(Peca q) {
        q.tamanho = Math.min(q.tamanho, Math.min(getWidth() / q.base.width(), getHeight() / q.base.height()));
        float t = q.tamanho;
        q.x = Math.max(-q.base.left * t, Math.min(getWidth() - q.base.right * t, q.x)); q.y = Math.max(-q.base.top * t, Math.min(getHeight() - q.base.bottom * t, q.y));
        poe(q.r, q.base, q);
        for (Um u : q.um) poe(u.r, u.base, q);
    }
    private static void poe(RectF r, RectF b, Peca q) { r.set(q.x + b.left * q.tamanho, q.y + b.top * q.tamanho, q.x + b.right * q.tamanho, q.y + b.bottom * q.tamanho); }

    boolean ajustando() { return ajusta; }
    /** No ajuste, o jogo não recebe botão nenhum. Ao sair, a arrumação fica guardada */
    void ajusta(boolean sim) { if (sim == ajusta) return; solta(); if (ajusta) guarda(); ajusta = sim; escolhida = null; invalidate(); }
    void original() { guardado.edit().remove(nome()).apply(); arruma(); }
    /** Falso: nenhum botão foi escolhido ainda */
    boolean cresce(float vezes) { if (escolhida == null) return false; escolhida.tamanho = Math.max(MENOR, Math.min(MAIOR, escolhida.tamanho * vezes)); assenta(escolhida); invalidate(); return true; }

    private void arrasta(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                Peca perto = null; float falta = d(20);
                for (Peca q : l) { float f = fora(q.r, e.getX(), e.getY(), q.um.size() == 1 && q.um.get(0).redondo || q.um.isEmpty()); if (f < falta) { falta = f; perto = q; } }
                escolhida = perto; dedo = e.getPointerId(0); antesX = e.getX(); antesY = e.getY();
                break;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
                if (escolhida != null && e.getPointerCount() == 2) { abertura = entre(e); tamanhoAntes = escolhida.tamanho; }
                break;
            case MotionEvent.ACTION_MOVE:
                if (escolhida == null) break;
                if (e.getPointerCount() >= 2) { if (abertura > 0) { escolhida.tamanho = Math.max(MENOR, Math.min(MAIOR, tamanhoAntes * entre(e) / abertura)); assenta(escolhida); } }
                else if (e.getPointerId(0) == dedo) { escolhida.x += e.getX() - antesX; escolhida.y += e.getY() - antesY; antesX = e.getX(); antesY = e.getY(); assenta(escolhida); }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                // o dedo que fica segue dali, sem pulo
                abertura = 0; int fica = e.getActionIndex() == 0 ? 1 : 0; dedo = e.getPointerId(fica); antesX = e.getX(fica); antesY = e.getY(fica);
                break;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: dedo = -1; abertura = 0; guarda(); break;
            default:
        }
        invalidate();
    }
    private static float entre(MotionEvent e) { return (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1)); }
    /** Quanto falta para o dedo chegar ao botão; dentro dele, menos do que zero, e menor quanto mais perto do meio */
    private static float fora(RectF r, float tx, float ty, boolean redondo) {
        if (redondo) return (float) Math.hypot(tx - r.centerX(), ty - r.centerY()) - r.width() / 2;
        float dx = Math.abs(tx - r.centerX()) - r.width() / 2, dy = Math.abs(ty - r.centerY()) - r.height() / 2;
        return dx <= 0 && dy <= 0 ? Math.max(dx, dy) : (float) Math.hypot(Math.max(0, dx), Math.max(0, dy));
    }

    // ---- O jogo ----

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (ajusta) { arrasta(e); return true; }
        int q = e.getActionMasked(), antes = apertados, b = 0;
        boolean fim = q == MotionEvent.ACTION_UP || q == MotionEvent.ACTION_CANCEL;
        int sai = q == MotionEvent.ACTION_POINTER_UP ? e.getActionIndex() : -1;
        if (alavanca != null && (q == MotionEvent.ACTION_DOWN || q == MotionEvent.ACTION_POINTER_DOWN) && dedo < 0) {
            float tx = e.getX(e.getActionIndex()), ty = e.getY(e.getActionIndex()), f = fora(alavanca.r, tx, ty, true);
            // encostado noutro botão, o dedo é do que estiver mais perto
            boolean dela = f < alavanca.r.width() * .2f;
            if (dela && f > 0) for (Peca o : l) for (Um u : o.um) dela &= fora(u.r, tx, ty, u.redondo) > 0;
            if (dela) dedo = e.getPointerId(e.getActionIndex());
        }
        if (fim || sai >= 0 && e.getPointerId(sai) == dedo) { dedo = -1; x = y = 0; }
        for (int i = 0; i < e.getPointerCount() && !fim; i++) {
            if (i == sai) continue;
            float tx = e.getX(i), ty = e.getY(i);
            if (e.getPointerId(i) == dedo && alavanca != null) {
                float raio = alavanca.r.width() / 2, vx = (tx - alavanca.x) / raio, vy = (alavanca.y - ty) / raio, n = (float) Math.hypot(vx, vy);
                x = n > 1 ? vx / n : vx; y = n > 1 ? vy / n : vy;
                continue;
            }
            // o polegar não acerta o meio: vale também um pouco em volta
            Um perto = null; float falta = d(14);
            for (Peca o : l) for (Um u : o.um) { float f = fora(u.r, tx, ty, u.redondo); if (f < falta) { falta = f; perto = u; } }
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
        for (Peca q : l) {
            for (Um u : q.um) {
                boolean sim = (a & u.bit) != 0;
                p.setStyle(Paint.Style.FILL); p.setColor(sim ? 0xFF2E9BFF : 0xFF16293F);
                float k = Math.min(d(16), u.r.height() / 3);
                if (u.redondo) c.drawOval(u.r, p); else c.drawRoundRect(u.r, k, k, p);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(d(1.5f)); p.setColor(sim ? 0xFF9ED2FF : 0xFF2C4D70);
                if (u.redondo) c.drawOval(u.r, p); else c.drawRoundRect(u.r, k, k, p);
                p.setStyle(Paint.Style.FILL); p.setColor(sim ? 0xFF07121F : 0xFFEAF4FF);
                p.setTextSize(u.nome.length() > 2 ? d(13) * q.tamanho : Math.min(d(30) * q.tamanho, u.r.height() * .42f));
                c.drawText(u.nome, u.r.centerX(), u.r.centerY() - (p.ascent() + p.descent()) / 2, p);
            }
            if (q == alavanca) {
                float raio = q.r.width() / 2;
                p.setStyle(Paint.Style.FILL); p.setColor(0xFF101E30); c.drawCircle(q.x, q.y, raio, p);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(d(1.5f)); p.setColor(0xFF2C4D70); c.drawCircle(q.x, q.y, raio, p);
                p.setStyle(Paint.Style.FILL); p.setColor(dedo >= 0 && !ajusta ? 0xFF2E9BFF : 0xFF2C4D70); c.drawCircle(q.x + x * raio * .6f, q.y - y * raio * .6f, raio * .45f, p);
            }
            if (ajusta) {
                float f = d(4);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(d(q == escolhida ? 3 : 1)); p.setColor(q == escolhida ? 0xFFFFB020 : 0xFF5C86B0);
                c.drawRoundRect(q.r.left - f, q.r.top - f, q.r.right + f, q.r.bottom + f, d(10), d(10), p);
            }
        }
    }
}
