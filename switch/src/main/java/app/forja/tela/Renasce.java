// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Process;

/** Num processo à parte e sem tela: encerra o app e o abre de novo, limpo */
public final class Renasce extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int pid = getIntent().getIntExtra("pid", 0);
        if (pid > 0 && pid != Process.myPid()) Process.killProcess(pid);   // só alcança processos deste app
        Forja.TELA.postDelayed(() -> {
            Intent i = getPackageManager().getLaunchIntentForPackage(getPackageName());
            if (i != null) startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
            overridePendingTransition(0, 0);
            Forja.TELA.postDelayed(() -> Process.killProcess(Process.myPid()), 1500);
        }, 250);
    }
}
