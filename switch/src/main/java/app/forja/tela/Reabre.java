// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;

import app.forja.core.Contrato;

/**
 * Entre um jogo e outro: pede ao jogo aberto que feche, com tudo guardado, espera o processo dele acabar e abre o pedido. Um processo que não acaba é encerrado: o jogo novo
 * sempre abre.
 */
public final class Reabre extends Activity {
    /** Quanto esperar por um jogo que já estava fechando, e por um que ainda vai guardar onde parou */
    private static final long FECHANDO = 10_000, GUARDANDO = 24_000;
    private long desde, limite;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent i = getIntent();
        String at = i.getStringExtra(Contrato.ATIVIDADE), p = i.getStringExtra(Contrato.PROCESSO);
        if (at == null || p == null) { finish(); return; }
        Intent jogo = new Intent(i).setClassName(getPackageName(), at).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        // só a um jogo que ainda está aberto: num processo que já está acabando, o pedido abriria o jogo novo e cairia junto com ele
        boolean aberto = AbreMais.aberto(this, p) && AbertoMais.qual(this, p.substring(1)) != null;
        if (aberto && !i.getBooleanExtra("forja.pediu", false)) { i.putExtra("forja.pediu", true); startActivity(new Intent(jogo)); }
        desde = SystemClock.elapsedRealtime(); limite = aberto ? GUARDANDO : FECHANDO;
        Forja.TELA.postDelayed(this::diz, 700);
        olha(jogo, p);
    }
    private void diz() {
        if (isDestroyed() || isFinishing()) return;
        float d = getResources().getDisplayMetrics().density;
        TextView t = new TextView(this);
        t.setText("Fechando o jogo anterior…"); t.setTextColor(0xFFEAF4FF); t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        t.setPadding((int) (24 * d), (int) (16 * d), (int) (24 * d), (int) (16 * d));
        GradientDrawable g = new GradientDrawable(); g.setColor(0xF0101B2D); g.setCornerRadius(18 * d); g.setStroke((int) d, 0xFF24405F); t.setBackground(g);
        FrameLayout f = new FrameLayout(this);
        f.addView(t, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        setContentView(f);
    }
    private void olha(Intent jogo, String p) {
        if (isDestroyed()) return;
        long t = SystemClock.elapsedRealtime() - desde;
        if (!AbreMais.aberto(this, p) || t > limite + 3000) { startActivity(jogo.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)); fim(); return; }
        if (t > limite) AbreMais.encerra(this, p);
        Forja.TELA.postDelayed(() -> olha(jogo, p), 150);
    }
    private void fim() { finish(); overridePendingTransition(0, 0); }
}
