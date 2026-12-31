// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import java.io.IOException;

import dev.peanuts.ui.Sheet;

/** Um .zip aberto com o Forja ou compartilhado com ele: se for um arquivo de saves, entra; se não, diz por que não e nada muda */
public final class RecebeSaves extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Uri u = Intent.ACTION_SEND.equals(getIntent().getAction()) ? getIntent().getParcelableExtra(Intent.EXTRA_STREAM) : getIntent().getData();
        if (u == null || !"content".equals(u.getScheme())) { finish(); return; }
        if (!Forja.permissao()) { fim("Falta uma permissão", "Abra o Forja, ligue o acesso aos arquivos e tente de novo."); return; }
        if (!Forja.acesso()) { fim("O cartão SD não está no aparelho", "O Forja está nele. Coloque o cartão e tente de novo."); return; }
        if (b != null) return;
        Partida.Espera e = new Partida.Espera(this, "Trazendo os saves");
        JogosPs2.varre(this);
        SavesForja.depois(() -> {
            String t, m;
            try {
                int n = SavesForja.traz(getApplicationContext(), u);
                t = n == 0 ? "Nada novo" : n == 1 ? "1 save novo" : n + " saves novos";
                m = n == 0 ? "Os saves deste arquivo já estavam aqui." : "Cada jogo deste aparelho já está com o save mais recente. Os outros ficam guardados na página Saves.";
                if (SavesForja.erro != null) m += "\n\n" + SavesForja.erro;
            } catch (IOException | RuntimeException x) { t = "O arquivo não entrou"; m = primeira(x.getMessage()) + ". Nenhum save mudou."; }
            String t1 = t, m1 = m;
            Forja.TELA.post(() -> { e.fecha(); fim(t1, m1); });
        });
    }
    static String primeira(String s) { return s == null || s.isEmpty() ? "Erro sem detalhes" : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    private void fim(String t, String m) {
        if (isFinishing() || isDestroyed()) return;
        new Sheet(this).setTitle(t).setMessage(m).setPositiveButton("Abrir o Forja", (d, w) -> startActivity(getPackageManager().getLaunchIntentForPackage(getPackageName())))
                .setNegativeButton("Fechar", null).setOnDismissListener(d -> finish()).show();
    }
}
