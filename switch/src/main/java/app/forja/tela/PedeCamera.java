// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Só o pedido da câmera, por cima de qualquer página: quem o abriu recebe a vez de volta com a resposta já dada */
public final class PedeCamera extends Activity {
    private static Runnable depois;
    private static Activity de;

    static void abre(Activity a, Runnable r) { depois = r; de = a; a.startActivity(new Intent(a, PedeCamera.class).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b == null) requestPermissions(new String[] {Manifest.permission.CAMERA}, Camera.PEDIDO);
    }
    @Override public void onRequestPermissionsResult(int pedido, String[] quais, int[] res) {
        super.onRequestPermissionsResult(pedido, quais, res);
        Runnable r = depois; Activity a = de;
        depois = null; de = null;
        boolean calado = !Camera.pode(this) && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA);
        finish();
        overridePendingTransition(0, 0);
        if (a == null || a.isDestroyed()) return;
        if (r != null) r.run();
        if (calado) Camera.semPermissao(a);
    }
}
