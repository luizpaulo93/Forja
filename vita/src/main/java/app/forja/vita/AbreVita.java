// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.vita;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Toast;

import org.vita3k.emulator.Emulator;
import org.vita3k.emulator.NativeLib;

import java.io.IOException;

import app.forja.core.Contrato;
import app.forja.tela.AbertoMais;
import app.forja.tela.Abertura;
import dev.peanuts.ui.Toasts;

/** A primeira tela de um jogo de PS Vita: as chamas, enquanto o Preparo instala o que é preciso. Depois quem segue é a JogoVita */
public final class AbreVita extends Activity {
    private Abertura abertura;
    private boolean fim;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent i = getIntent();
        String chave = i.getStringExtra(Contrato.SERIAL);
        if (chave == null || i.getStringExtra(Contrato.PASTA) == null || i.getStringExtra(Contrato.JOGO) == null) { finish(); return; }
        if (Iniciador.erro == null && NativeLib.INSTANCE.isInitialized() && NativeLib.INSTANCE.isAppRunning()) { segue(); return; }   // um jogo já está aberto: é ele que decide se fecha
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setDecorFitsSystemWindows(false);
        WindowManager.LayoutParams p = getWindow().getAttributes();
        p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        getWindow().setAttributes(p);
        setContentView(abertura = new Abertura(this, i.getStringExtra(Contrato.CAPA), i.getStringExtra(Contrato.NOME), "Abrindo o jogo"));
        some();
        if (b != null) return;                         // a tela foi refeita com o preparo andando
        AbertoMais.abriu(this, "vita", chave);
        new Thread(() -> {
            try { new Preparo(getApplicationContext(), i, this::diz).tudo(); }
            catch (IOException | RuntimeException | LinkageError e) {
                Log.e("Forja", "vita: ", e);
                String m = e.getMessage() == null ? "o motor falhou" : e.getMessage();
                runOnUiThread(() -> { Toasts.makeText(this, "Este jogo não abriu: " + m, Toast.LENGTH_LONG).show(); sai(); });
                return;
            }
            runOnUiThread(() -> { if (!fim) segue(); });
        }, "forja-preparo").start();
    }
    private void diz(String s) { runOnUiThread(() -> { if (abertura != null) abertura.diz(s); }); }

    private void segue() {
        startActivity(new Intent(getIntent()).setClass(this, JogoVita.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION).putExtra(Emulator.EXTRA_TITLE_ID, getIntent().getStringExtra(Contrato.SERIAL)));
        finish();
        overridePendingTransition(0, 0);
    }

    /** Sair no meio: a instalação para com o processo, e recomeça do início na próxima vez */
    private void sai() {
        if (fim) return;
        fim = true;
        AbertoMais.fechou(this, "vita");
        finishAndRemoveTask();
        getWindow().getDecorView().postDelayed(() -> android.os.Process.killProcess(android.os.Process.myPid()), 700);
    }
    @Override public void onBackPressed() { sai(); }
    /** Outro jogo foi pedido enquanto este é preparado */
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); if (!java.util.Objects.equals(i.getStringExtra(Contrato.SERIAL), getIntent().getStringExtra(Contrato.SERIAL))) sai(); }
    @Override public void onWindowFocusChanged(boolean on) { super.onWindowFocusChanged(on); if (on) some(); }
    private void some() {
        WindowInsetsController c = getWindow().getInsetsController();
        if (c == null) return;
        c.hide(WindowInsets.Type.systemBars());
        c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    }
}
