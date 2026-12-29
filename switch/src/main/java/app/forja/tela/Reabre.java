// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

import app.forja.core.Contrato;

/** Sem tela: pede ao jogo aberto que feche, com tudo guardado, espera o processo dele acabar e abre o pedido */
public final class Reabre extends Activity {
    private int voltas;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent i = getIntent();
        String at = i.getStringExtra(Contrato.ATIVIDADE), p = i.getStringExtra(Contrato.PROCESSO);
        if (at == null || p == null) { finish(); return; }
        Intent jogo = new Intent(i).setClassName(getPackageName(), at).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (AbreMais.aberto(this, p) && !i.getBooleanExtra("forja.pediu", false)) { i.putExtra("forja.pediu", true); startActivity(new Intent(jogo)); }
        olha(jogo, p);
    }
    private void olha(Intent jogo, String p) {
        if (isDestroyed()) return;
        if (!AbreMais.aberto(this, p)) { startActivity(jogo); fim(); return; }
        if (voltas++ > 60) { dev.peanuts.ui.Toasts.makeText(this, "O jogo anterior ainda está fechando. Tente de novo", android.widget.Toast.LENGTH_LONG).show(); fim(); return; }
        Forja.TELA.postDelayed(() -> olha(jogo, p), 150);
    }
    private void fim() { finish(); overridePendingTransition(0, 0); }
}
