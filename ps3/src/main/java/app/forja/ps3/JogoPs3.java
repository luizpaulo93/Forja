// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.ps3;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.SparseArray;
import android.util.SparseIntArray;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Locale;

import app.forja.core.Contrato;
import app.forja.tela.AbertoMais;
import app.forja.tela.Opcoes;
import app.forja.tela.Ps3;
import dev.peanuts.app.Qualidade;
import dev.peanuts.ui.Sheet;
import dev.peanuts.ui.Toasts;

/** Um programa de PS3 na tela, no motor do Forja */
public final class JogoPs3 extends Activity implements app.forja.tela.Ajuda.DeConsole, SurfaceHolder.Callback, Motor.Ouvinte {
    private static final String TAG = "Forja";
    final Handler mao = new Handler(Looper.getMainLooper());
    String chave, nome;
    private SurfaceView video; private Toque toque; private TextView medidor; private MenuPs3 menu;
    private boolean aberto, menuAberto, naFrente, fim, terminou;
    private int tBits; private final float[] tEixos = new float[4];
    private final SparseIntArray teclas = new SparseIntArray(); private final SparseArray<float[]> eixos = new SparseArray<>();
    private File tempo;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent i = getIntent();
        String jogo = i.getStringExtra(Contrato.JOGO), pasta = i.getStringExtra(Contrato.PASTA);
        chave = i.getStringExtra(Contrato.SERIAL); nome = i.getStringExtra(Contrato.NOME);
        if (jogo == null || chave == null || pasta == null) { finish(); return; }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setDecorFitsSystemWindows(false);
        WindowManager.LayoutParams p = getWindow().getAttributes();
        p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        getWindow().setAttributes(p);
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(Color.BLACK);
        video = new SurfaceView(this);
        video.getHolder().addCallback(this);
        f.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        toque = new Toque(this, (bits, lx, ly, rx, ry) -> { tBits = bits; tEixos[0] = lx; tEixos[1] = ly; tEixos[2] = rx; tEixos[3] = ry; junta(); }, this::abreMenu);
        f.addView(toque, new FrameLayout.LayoutParams(-1, -1));
        medidor = new TextView(this);
        medidor.setTextColor(0xFFEAF4FF); medidor.setTextSize(12); medidor.setShadowLayer(4, 0, 0, Color.BLACK);
        medidor.setPadding(dp(12), dp(8), dp(12), dp(8));
        f.addView(medidor, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        app.forja.tela.Abertura abertura = new app.forja.tela.Abertura(this, i.getStringExtra(Contrato.CAPA), nome, "Abrindo o programa");
        f.addView(abertura, new FrameLayout.LayoutParams(-1, -1));
        mostrou(abertura, 0);
        setContentView(f);
        f.addOnLayoutChangeListener((v, l, t, r, bb, ol, ot, or, ob) -> { if (r - l != or - ol || bb - t != ob - ot) mao.post(this::proporcao); });
        f.setOnApplyWindowInsetsListener((v, n) -> { android.graphics.Insets k = n.getInsets(WindowInsets.Type.displayCutout()); toque.margens(k.left, k.top, k.right, k.bottom); return n; });
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::abreMenu);
        some();
        File dados = new File(pasta, app.forja.core.Pastas.SAVES);
        dados.mkdirs();
        tempo = new File(getFilesDir(), "mais-tempo/ps3-" + chave);
        Motor.ouvinte = this;
        aberto = true;
        AbertoMais.abriu(this, "ps3", chave);
        abertaEm = valor(Ps3.RESOLUCAO);
        Motor.abre(jogo, dados.getPath(), num(Ps3.RESOLUCAO), i.getIntExtra("forja.registro", 1));
        aplica();
        mao.postDelayed(relogio, 1000);
    }

    /** A abertura sai na primeira imagem; se ela não vier em dez segundos, sai do mesmo jeito */
    private void mostrou(app.forja.tela.Abertura v, int vez) { mao.postDelayed(() -> { if (fim) return; if (vez > 200 || Motor.medidas()[0] > 0) v.some(); else mostrou(v, vez + 1); }, 50); }

    /** O Voltar de quem não usa o gesto novo do Android: sem isto, ele fecharia o programa */
    @Override public void onBackPressed() { abreMenu(); }

    @Override public String console() { return "PS3"; }
    int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    String valor(Opcoes.Opcao q) { return Ps3.MAIS.valor(this, chave, q); }
    int num(Opcoes.Opcao q) { try { return Integer.parseInt(valor(q)); } catch (NumberFormatException e) { return 0; } }

    // ---- O que o motor diz ----

    @Override public void aviso(String s) { mao.post(() -> { if (!fim && !s.isEmpty()) new Sheet(this).setTitle(nome).setMessage(s).setPositiveButton("Entendi", null).show(); }); }
    @Override public void fim(int codigo, String erro) {
        Log.i(TAG, "ps3: terminou, código " + codigo + (erro.isEmpty() ? "" : ", " + erro));
        mao.post(() -> {
            terminou = true;
            if (fim) return;
            if (erro.isEmpty()) { sai(); return; }
            larga();
            new Sheet(this).setTitle(Motor.medidas()[0] > 0 ? "O programa parou" : "Este programa não abriu").setMessage(erro.substring(0, 1).toUpperCase(Locale.ROOT) + erro.substring(1) + ".").setPositiveButton("Fechar", (d, w) -> sai()).setOnCancelListener(d -> sai()).show();
        });
    }
    @Override public void vibra(int j, int fraco, int forte) {
        mao.post(() -> {
            android.os.Vibrator v = null;
            if (j < ordem.size()) { InputDevice d = InputDevice.getDevice(ordem.get(j)); if (d != null) v = d.getVibratorManager().getDefaultVibrator(); }
            if (v == null || !v.hasVibrator()) return;
            int f = Math.max(fraco != 0 ? 90 : 0, forte);
            if (f == 0 || !naFrente || menuAberto) v.cancel(); else v.vibrate(android.os.VibrationEffect.createOneShot(1000, v.hasAmplitudeControl() ? Math.min(255, f) : android.os.VibrationEffect.DEFAULT_AMPLITUDE));
        });
    }

    // ---- Os ajustes ----

    void aplica() {
        if (!aberto) return;
        Motor.volume(num(Ps3.VOLUME) / 100f);
        toque.tamanho = num(Ps3.TAMANHO) / 100f; toque.forca = num(Ps3.FORCA) / 100f; toque.vibra = num(Ps3.VIBRA) == 1;
        toque.arruma();
        mostraToque();
        medidor.setVisibility(num(Ps3.MEDIDOR) == 1 ? View.VISIBLE : View.GONE);
        proporcao();
    }
    private void proporcao() {
        View c = findViewById(android.R.id.content);
        int w = c.getWidth(), h = c.getHeight();
        if (w == 0 || h == 0) return;
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) video.getLayoutParams();
        int l = -1, a = -1;
        if (!valor(Ps3.PROPORCAO).equals("cheia")) { if (w * 9 > h * 16) { l = h * 16 / 9; a = h; } else { l = w; a = w * 9 / 16; } }
        if (p.width == l && p.height == a) return;
        p.width = l; p.height = a;
        video.setLayoutParams(p);
    }
    private static boolean ehControle(InputDevice d) { return (d.getSources() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD && d.hasKeys(KeyEvent.KEYCODE_BUTTON_A)[0]; }
    private boolean temControle() { for (int id : InputDevice.getDeviceIds()) { InputDevice d = InputDevice.getDevice(id); if (d != null && !d.isVirtual() && ehControle(d)) return true; } return false; }
    private void mostraToque() { String v = valor(Ps3.TOQUE); toque.setVisibility(v.equals("nao") || v.equals("auto") && temControle() ? View.INVISIBLE : View.VISIBLE); }

    // ---- De segundo em segundo ----

    private int segundos, lentos; private float antes;
    private final Runnable relogio = new Runnable() {
        @Override public void run() {
            if (fim) return;
            mao.postDelayed(this, 1000);
            float[] m = Motor.medidas();
            float q = m[0] - antes; antes = m[0];
            if (!naFrente || menuAberto || terminou) return;
            segundos++;
            if (segundos % 30 == 0) anotaTempo();
            if (medidor.getVisibility() == View.VISIBLE) medidor.setText(String.format(Locale.getDefault(), "%.0f quadros/s  ·  %.0f x %.0f", q, m[2], m[3]));
            if (segundos % 10 == 0) Log.i(TAG, "ps3 " + chave + ": " + Math.round(q) + " quadros/s, " + Math.round(m[2]) + "x" + Math.round(m[3]) + ", faltas de som " + Math.round(m[4]) + ", quadros " + Math.round(m[0]));
            // Automático: um programa que não chega perto de 30 quadros em 720p abre em 480p na próxima vez
            if (Ps3.MAIS.nivel(JogoPs3.this, chave) == Qualidade.AUTOMATICO && m[3] > 480 && segundos > 5) {
                lentos = q > 0 && q < 26 ? lentos + 1 : 0;
                if (lentos == 12) { Ps3.opcoes(JogoPs3.this).escreve(chave, "medido", "480"); Log.i(TAG, "ps3 automático: 480p na próxima vez"); }
            }
        }
    };
    private void anotaTempo() {
        try {
            tempo.getParentFile().mkdirs();
            long t = 0;
            try { t = Long.parseLong(new String(Files.readAllBytes(tempo.toPath()), StandardCharsets.UTF_8).trim()); } catch (IOException | NumberFormatException e) { /* a primeira vez */ }
            Files.write(tempo.toPath(), Long.toString(t + 30_000).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) { Log.w(TAG, "tempo: " + e); }
    }

    // ---- A vida da tela ----

    @Override public void surfaceCreated(SurfaceHolder h) { }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int a) { if (aberto) Motor.janela(h.getSurface()); }
    @Override public void surfaceDestroyed(SurfaceHolder h) { if (aberto) Motor.janela(null); }
    @Override protected void onResume() { super.onResume(); naFrente = true; some(); if (aberto) { mostraToque(); if (!menuAberto) Motor.pausa(false); } }
    @Override protected void onPause() { super.onPause(); naFrente = false; if (aberto && !fim) { larga(); Motor.pausa(true); } }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); if (chave != null && !chave.equals(i.getStringExtra(Contrato.SERIAL)) || i.getBooleanExtra(Contrato.RECOMECA, false)) sai(); }
    @Override public void onWindowFocusChanged(boolean on) { super.onWindowFocusChanged(on); if (on) some(); }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); some(); }
    private void some() {
        WindowInsetsController c = getWindow().getInsetsController();
        if (c == null) return;
        c.hide(WindowInsets.Type.systemBars());
        c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    }

    /** O programa recebe o aviso de saída, como no console, e tem um instante para gravar o que quiser */
    void sai() {
        if (fim) return;
        fim = true;
        AbertoMais.fechou(this, "ps3");
        if (terminou || !aberto) { finish(); return; }
        Motor.volume(0); Motor.pausa(false); Motor.pedeSaida();
        mao.postDelayed(new Runnable() { int vez; @Override public void run() { if (terminou || ++vez > 12) finish(); else mao.postDelayed(this, 100); } }, 100);
    }
    @Override protected void onDestroy() {
        super.onDestroy();
        if (isFinishing()) { mao.removeCallbacksAndMessages(null); android.os.Process.killProcess(android.os.Process.myPid()); }   // o próximo programa começa num processo limpo
    }

    void abreMenu() {
        if (!aberto || fim || terminou) return;
        if (menuAberto) { menu.volta(); return; }
        menuAberto = true;
        larga();
        Motor.pausa(true);
        menu = new MenuPs3(this);
        menu.mostra();
    }
    void fechouMenu() { menuAberto = false; aplica(); some(); if (naFrente && !fim) Motor.pausa(false); }
    /** A resolução com que este programa abriu. O automático pode já ter anotado outra para a próxima vez */
    String abertaEm = "";
    void reabre() {
        startActivity(new Intent(getIntent()).setClassName(getPackageName(), Contrato.REABRE).putExtra(Contrato.ATIVIDADE, getClass().getName()).putExtra(Contrato.PROCESSO, ":ps3").putExtra("forja.pediu", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        sai();
    }

    // ---- Controles ----

    private final ArrayList<Integer> ordem = new ArrayList<>();
    private int jogador(InputDevice d) {
        if (d == null || !ehControle(d)) return 0;
        int i = ordem.indexOf(d.getId());
        if (i < 0) { ordem.removeIf(x -> InputDevice.getDevice(x) == null); ordem.add(d.getId()); i = ordem.size() - 1; Motor.controles(Math.max(1, ordem.size())); }
        return Math.min(i, 6);
    }
    /** Pelo lugar: o botão de baixo é o X */
    private static int botao(int k) {
        switch (k) {
            case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_Z: return Toque.XIS;
            case KeyEvent.KEYCODE_BUTTON_B: case KeyEvent.KEYCODE_X: return Toque.CIRCULO;
            case KeyEvent.KEYCODE_BUTTON_X: case KeyEvent.KEYCODE_A: return Toque.QUADRADO;
            case KeyEvent.KEYCODE_BUTTON_Y: case KeyEvent.KEYCODE_S: return Toque.TRIANGULO;
            case KeyEvent.KEYCODE_BUTTON_L1: case KeyEvent.KEYCODE_Q: return Toque.L1;
            case KeyEvent.KEYCODE_BUTTON_R1: case KeyEvent.KEYCODE_W: return Toque.R1;
            case KeyEvent.KEYCODE_BUTTON_L2: return Toque.L2;
            case KeyEvent.KEYCODE_BUTTON_R2: return Toque.R2;
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return Toque.L3;
            case KeyEvent.KEYCODE_BUTTON_THUMBR: return Toque.R3;
            case KeyEvent.KEYCODE_BUTTON_SELECT: case KeyEvent.KEYCODE_SHIFT_RIGHT: return Toque.SELECT;
            case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_ENTER: return Toque.START;
            case KeyEvent.KEYCODE_DPAD_UP: return Toque.CIMA;
            case KeyEvent.KEYCODE_DPAD_DOWN: return Toque.BAIXO;
            case KeyEvent.KEYCODE_DPAD_LEFT: return Toque.ESQ;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return Toque.DIR;
            default: return 0;
        }
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (!aberto || menuAberto || fim) return super.dispatchKeyEvent(e);
        int k = e.getKeyCode(); boolean baixo = e.getAction() == KeyEvent.ACTION_DOWN;
        if (k == KeyEvent.KEYCODE_BUTTON_MODE || k == KeyEvent.KEYCODE_ESCAPE) { if (baixo && e.getRepeatCount() == 0) abreMenu(); return true; }
        int b = botao(k);
        if (b == 0) return super.dispatchKeyEvent(e);
        int j = jogador(e.getDevice()), v = teclas.get(j);
        teclas.put(j, baixo ? v | b : v & ~b);
        junta();
        return true;
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (!aberto || menuAberto || (e.getSource() & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK) return super.dispatchGenericMotionEvent(e);
        float hx = e.getAxisValue(MotionEvent.AXIS_HAT_X), hy = e.getAxisValue(MotionEvent.AXIS_HAT_Y), l = Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE)), r = Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS));
        int b = (hx < -.5f ? Toque.ESQ : hx > .5f ? Toque.DIR : 0) | (hy < -.5f ? Toque.CIMA : hy > .5f ? Toque.BAIXO : 0) | (l > .3f ? Toque.L2 : 0) | (r > .3f ? Toque.R2 : 0);
        eixos.put(jogador(e.getDevice()), new float[] {e.getAxisValue(MotionEvent.AXIS_X), e.getAxisValue(MotionEvent.AXIS_Y), e.getAxisValue(MotionEvent.AXIS_Z), e.getAxisValue(MotionEvent.AXIS_RZ), b});
        junta();
        return true;
    }
    private void larga() { toque.solta(); teclas.clear(); eixos.clear(); junta(); }
    private static int byteDe(float v) { return Math.max(0, Math.min(255, Math.round(128 + v * 127.5f))); }
    private void junta() {
        if (!aberto) return;
        for (int j = 0; j < Math.max(1, Math.min(7, ordem.size())); j++) {
            float[] x = eixos.get(j); float[] s = {0, 0, 0, 0};
            int b = teclas.get(j) | (x == null ? 0 : (int) x[4]) | (j == 0 ? tBits : 0);
            for (int k = 0; k < 4; k++) { if (x != null && Math.abs(x[k]) > .06f) s[k] = x[k]; if (j == 0 && tEixos[k] != 0) s[k] = tEixos[k]; }
            Motor.controle(j, b, byteDe(s[0]), byteDe(s[1]), byteDe(s[2]), byteDe(s[3]));
        }
    }
}
