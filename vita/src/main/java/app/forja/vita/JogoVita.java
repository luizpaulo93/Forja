// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.vita;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.vita3k.emulator.Emulator;
import org.vita3k.emulator.NativeLib;
import org.vita3k.emulator.data.NativeImeState;
import org.vita3k.emulator.overlay.InputOverlay;
import org.vita3k.emulator.overlay.OverlayConfig;
import org.vita3k.emulator.overlay.OverlayState;
import org.vita3k.emulator.overlay.OverlayStore;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Locale;

import app.forja.core.Contrato;
import app.forja.tela.AbertoMais;
import app.forja.tela.Abertura;
import app.forja.tela.Ajuda;
import app.forja.tela.Opcoes;
import app.forja.tela.Vita;
import dev.peanuts.app.Qualidade;
import dev.peanuts.app.R;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Toasts;

/** Um jogo de PS Vita na tela. O motor, os controles e o teclado são da Emulator; daqui são as chamas, o menu, os botões, a medida da fluidez e a saída */
public final class JogoVita extends Emulator implements Ajuda.DeConsole {
    private static final String TAG = "Forja";
    final Handler mao = new Handler(Looper.getMainLooper());
    String chave, nome;
    private Abertura abertura;
    private TextView medidor, teclado;
    private LinearLayout barra;
    private MenuVita menu;
    private boolean editando, naFrente, apareceu, saindo;
    private int segundos, lentos, vistos;

    @Override public String console() { return "Vita"; }
    @Override protected String pastaDoMotor() { return Preparo.motor(); }

    @Override protected void onCreate(Bundle b) {
        Intent i = getIntent();
        chave = i.getStringExtra(Contrato.SERIAL); nome = i.getStringExtra(Contrato.NOME);
        super.onCreate(b);
        if (isFinishing()) return;
        if (Iniciador.erro != null || chave == null) { finish(); return; }
        medidor = new TextView(this);
        medidor.setTextColor(0xFFEAF4FF); medidor.setTextSize(12); medidor.setShadowLayer(4, 0, 0, Color.BLACK);
        medidor.setPadding(PUi.dp(this, 12), PUi.dp(this, 8), PUi.dp(this, 12), PUi.dp(this, 8));
        poe(medidor, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START));
        medidor.setVisibility(View.GONE);
        teclado = PUi.body(this, "");
        teclado.setBackgroundColor(PUi.col(this, R.color.pn_card));
        int m = PUi.dp(this, 14);
        teclado.setPadding(m, m, m, m);
        teclado.setVisibility(View.GONE);
        poe(teclado, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        abertura = new Abertura(this, i.getStringExtra(Contrato.CAPA), nome, "Abrindo o jogo");
        poe(abertura, new FrameLayout.LayoutParams(-1, -1));
        AbertoMais.abriu(this, "vita", chave);
        ritmo();
        mao.postDelayed(primeira, 300);
        mao.postDelayed(relogio, 1000);
    }
    private void poe(View v, FrameLayout.LayoutParams p) { ((ViewGroup) findViewById(android.R.id.content)).addView(v, p); }

    /** A tela do aparelho passa a trocar de imagem num ritmo que combina com o do jogo */
    private void ritmo() {
        View v = video(findViewById(android.R.id.content));
        if (!(v instanceof SurfaceView)) return;
        SurfaceHolder h = ((SurfaceView) v).getHolder();
        h.addCallback(new SurfaceHolder.Callback() {
            @Override public void surfaceCreated(SurfaceHolder x) { }
            @Override public void surfaceDestroyed(SurfaceHolder x) { }
            @Override public void surfaceChanged(SurfaceHolder x, int f, int w, int a) { try { x.getSurface().setFrameRate(60, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT); } catch (IllegalStateException | IllegalArgumentException e) { Log.i(TAG, "vita: ritmo: " + e); } }
        });
    }
    private static View video(View v) {
        if (v instanceof org.vita3k.emulator.EmuSurface) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { View x = video(((ViewGroup) v).getChildAt(i)); if (x != null) return x; }
        return null;
    }

    // ---- A primeira imagem, e o relógio ----

    private final Runnable primeira = new Runnable() {
        private int vez;
        @Override public void run() {
            if (saindo || isFinishing()) return;
            float[] m = NativeLib.INSTANCE.takeStats();
            vistos = m[0] > 0 ? vistos + 1 : vistos;
            if (vistos >= 2 && NativeLib.INSTANCE.isAppRunning()) { apareceu(); return; }
            if (++vez == 40) abertura.diz("Preparando o jogo. A primeira vez demora mais");
            if (vez == 400) abertura.some();            // dois minutos: nada fica escondido
            mao.postDelayed(this, 300);
        }
    };
    private void apareceu() {
        apareceu = true;
        abertura.some();
        app.forja.core.DriverDeVideo.andou(getFilesDir(), ":vita");
        Log.i(TAG, "vita: " + chave + " mostrou a primeira imagem");
        botoesDaTela();
    }

    private final Runnable relogio = new Runnable() {
        @Override public void run() {
            if (saindo || isFinishing()) return;
            mao.postDelayed(this, 1000);
            if (!naFrente || ocupado() || !apareceu) return;
            segundos++;
            if (segundos % 30 == 0) tempo(30_000);
            float[] m = NativeLib.INSTANCE.takeStats();
            if (medidor.getVisibility() == View.VISIBLE) medidor.setText(String.format(Locale.getDefault(), "%.0f quadros/s  ·  pior %.0f ms  ·  %s", m[0], m[1], Vita.RESOLUCAO.nome(v(Vita.RESOLUCAO))));
            if (segundos % 10 == 0) Log.i(TAG, "vita " + chave + ": " + Math.round(m[0]) + " quadros/s, pior " + Math.round(m[1]) + " ms");
            mede(m[0]);
        }
    };

    /** Automático: o jogo não chega aos 30 quadros na maior parte de um minuto. A resolução só muda com o jogo fechado, então o degrau de baixo fica para a próxima abertura */
    private void mede(float fps) {
        if (segundos < 60 || Vita.MAIS.nivel(this, chave) != Qualidade.AUTOMATICO) return;                    // no começo o motor ainda traduz o jogo e prepara os efeitos
        if (fps > 0 && fps < 26) lentos++; else if (fps >= 26 && lentos > 0) lentos--;
        if (lentos < 40) return;
        lentos = Integer.MIN_VALUE / 2;                                                                       // uma vez por abertura
        int i = Arrays.asList(Vita.DEGRAUS).indexOf(v(Vita.RESOLUCAO));
        if (i <= 0) return;
        Vita.opcoes(this).escreve(chave, "medido", Vita.DEGRAUS[i - 1]);
        Log.i(TAG, "vita automático: " + chave + " desce para " + Vita.DEGRAUS[i - 1]);
        Toasts.makeText(this, "Este jogo está pesado aqui. Na próxima vez que abrir, a resolução baixa um degrau", Toast.LENGTH_LONG).show();
    }

    private void tempo(long ms) {
        File f = new File(getFilesDir(), "mais-tempo/vita-" + chave);
        new Thread(() -> {
            try {
                f.getParentFile().mkdirs();
                long t = 0;
                try { t = Long.parseLong(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim()); } catch (IOException | NumberFormatException e) { /* a primeira vez */ }
                Files.write(f.toPath(), Long.toString(t + ms).getBytes(StandardCharsets.UTF_8));
            } catch (IOException e) { Log.w(TAG, "tempo: " + e); }
        }).start();
    }

    // ---- Os ajustes ----

    String v(Opcoes.Opcao q) { return Vita.valor(this, chave, q); }
    void aplica() { Preparo.ajustes(getApplicationContext(), chave, null); botoesDaTela(); }

    @Override protected void botoesDaTela() {
        InputOverlay o = getmOverlay();
        if (o == null || chave == null) return;
        String t = v(Vita.TOQUE);
        boolean some = menu != null || !apareceu || t.equals("nao") || t.equals("auto") && controleLigado;
        int m = InputOverlay.OVERLAY_MASK_BASIC | (v(Vita.TRASEIRO).equals("1") ? InputOverlay.OVERLAY_MASK_TOUCH_SCREEN_SWITCH : 0) | (v(Vita.EXTRAS).equals("1") ? InputOverlay.OVERLAY_MASK_L2R2 | InputOverlay.OVERLAY_MASK_L3R3 : 0);
        setControllerOverlayScale(Integer.parseInt(v(Vita.TAMANHO)) / 100f);
        setControllerOverlayOpacity(Integer.parseInt(v(Vita.FORCA)));
        setControllerOverlayState(some && !editando ? 0 : m, editando, false);
        if (medidor != null) medidor.setVisibility(v(Vita.MEDIDOR).equals("1") ? View.VISIBLE : View.GONE);
    }

    // ---- O menu ----

    @Override protected boolean ocupado() { return menu != null || editando; }
    @Override protected void voltar() { if (editando) edita(false); else if (menu != null) menu.volta(); else abreMenu(); }
    @Override public void openPauseMenuFromController() { runOnUiThread(this::voltar); }

    private void para(boolean sim) {
        NativeLib.INSTANCE.setInputIntercepted(sim);
        NativeLib.INSTANCE.setPauseReasonEnabled(NativeLib.PAUSE_REASON_MENU, sim);
    }
    private void abreMenu() {
        if (!apareceu || saindo) { if (!saindo) sai(); return; }
        releaseControllerOverlayInputs();
        prepareImeForPauseMenu();
        para(true);
        menu = new MenuVita(this);
        menu.mostra();
        botoesDaTela();
    }
    void fechouMenu() {
        menu = null;
        aplica();
        if (!editando) { para(false); restoreImeAfterPauseMenu(); focusGameSurface(); }
    }

    /** Arrastar os botões da tela. O lugar deles é só deste jogo */
    void edita(boolean on) {
        editando = on;
        if (on) {
            barra = PUi.row(this);
            barra.setGravity(Gravity.CENTER);
            barra.addView(PUi.button(this, "Pronto", PUi.Kind.PRIMARY, v -> edita(false)));
            View p = PUi.button(this, "Voltar ao lugar de sempre", PUi.Kind.TONAL, v -> { InputOverlay o = getmOverlay(); if (o != null) o.resetButtonPlacement(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.leftMargin = PUi.dp(this, 10);
            barra.addView(p, lp);
            poe(barra, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            botoesDaTela();
            return;
        }
        if (barra != null) ((ViewGroup) barra.getParent()).removeView(barra);
        barra = null;
        OverlayConfig q = OverlayStore.loadConfig(this, chave, true);
        OverlayStore.saveGameOverride(this, chave, new OverlayState(q, captureControllerOverlayLayout()));
        botoesDaTela();
        para(false);
        focusGameSurface();
    }

    // ---- O teclado do jogo ----

    @Override protected void imeMudou(NativeImeState s) {
        imeAgora = s;
        if (teclado == null) return;
        boolean on = s != null && (s.getSceImeActive() || s.getDialogActive());
        teclado.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on) teclado.setText(s.getText().isEmpty() ? "Escreva e toque em concluir" : s.getText());
    }
    @Override protected void poeNaFrente() {
        for (View x : new View[] {medidor, teclado, barra, abertura}) if (x != null && x.getParent() != null) x.bringToFront();
        if (menu != null) menu.frente();
    }

    // ---- A vida da tela ----

    @Override protected void onResume() { super.onResume(); naFrente = true; }
    @Override protected void onPause() { naFrente = false; super.onPause(); }
    @Override protected void onNewIntent(Intent i) {
        // o mesmo jogo volta para a frente como estava; outro, ou o mesmo do começo, espera este fechar (app.forja.tela.Reabre)
        if (chave != null && !chave.equals(i.getStringExtra(Contrato.SERIAL)) || i.getBooleanExtra(Contrato.RECOMECA, false)) sai();
    }

    /** O motor fecha o jogo com tudo gravado, e só então a tela sai */
    void sai() {
        if (saindo) return;
        saindo = true;
        if (menu != null) { menu.tira(); menu = null; }
        AbertoMais.fechou(this, "vita");
        app.forja.core.DriverDeVideo.andou(getFilesDir(), ":vita");                  // sair antes da primeira imagem não é culpa do driver
        try {
            NativeLib.INSTANCE.setPauseReasonEnabled(NativeLib.PAUSE_REASON_MENU, false);
            NativeLib.INSTANCE.requestAppQuit();
        } catch (RuntimeException | LinkageError e) { Log.w(TAG, "vita: sair: " + e); }
        espera(0);
    }
    private void espera(int vez) {
        boolean anda = false;
        try { anda = NativeLib.INSTANCE.isAppRunning(); } catch (LinkageError e) { /* não há motor */ }
        if (anda && vez < 60) { mao.postDelayed(() -> espera(vez + 1), 100); return; }
        if (!isFinishing()) finish();
    }
    void reabre() {
        startActivity(new Intent(getIntent()).setClassName(getPackageName(), Contrato.REABRE).putExtra(Contrato.ATIVIDADE, Contrato.ATIVIDADE_VITA).putExtra(Contrato.PROCESSO, ":vita").putExtra(Contrato.RECOMECA, false).putExtra("forja.pediu", true).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        sai();
    }
    @Override protected void onDestroy() {
        mao.removeCallbacksAndMessages(null);
        if (!saindo && !apareceu && isFinishing()) Toasts.makeText(getApplicationContext(), "Este jogo não abriu. Ele pode ainda não funcionar no motor, ou estar incompleto ou com a proteção da loja", Toast.LENGTH_LONG).show();
        if (isFinishing()) AbertoMais.fechou(this, "vita");
        super.onDestroy();
        if (isFinishing()) android.os.Process.killProcess(android.os.Process.myPid());   // o próximo jogo começa num processo limpo
    }
}
