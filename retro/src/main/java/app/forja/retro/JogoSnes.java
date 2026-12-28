// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.retro;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.SparseIntArray;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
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
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import app.forja.core.Contrato;
import app.forja.tela.Opcoes;
import app.forja.tela.Snes;
import dev.peanuts.app.Qualidade;
import dev.peanuts.ui.Toasts;

/** O jogo de Super Nintendo na tela: abre de onde parou, guarda o ponto sozinho, e leva os botões da tela e dos controles ao núcleo */
public final class JogoSnes extends Activity implements app.forja.tela.Ajuda.DeConsole, SurfaceHolder.Callback, DisplayManager.DisplayListener {
    private static final String TAG = "Forja";
    private static final long DE_TEMPO_EM_TEMPO = 45_000;
    static final String[] NUCLEOS = {"bsnes 11fa5e7", "bsnes-hd fc26b25"};

    final Handler mao = new Handler(Looper.getMainLooper());
    private final ExecutorService disco = Executors.newSingleThreadExecutor();
    SurfaceView video; Toque toque; Estados estados; String chave, nome;
    private TextView medidor;
    private MenuSnes menu;
    private boolean aberto, larga, acelerando, menuAberto, naFrente, fim, meu;
    private File tempo, saves;
    private int toques;
    private final SparseIntArray teclas = new SparseIntArray(), eixos = new SparseIntArray();
    private long desde;
    private int lentos, folgados;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent i = getIntent();
        String jogo = i.getStringExtra(Contrato.JOGO);
        chave = i.getStringExtra(Contrato.SERIAL); nome = i.getStringExtra(Contrato.NOME);
        String pasta = i.getStringExtra(Contrato.PASTA);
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
        f.addView(video, cheio());
        toque = new Toque(this, bits -> { toques = bits; junta(); }, this::abreMenu, this::acelera);
        f.addView(toque, cheio());
        medidor = new TextView(this);
        medidor.setTextColor(0xFFEAF4FF); medidor.setTextSize(12); medidor.setShadowLayer(4, 0, 0, Color.BLACK);
        medidor.setPadding(dp(12), dp(8), dp(12), dp(8));
        f.addView(medidor, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START));
        setContentView(f);
        f.setOnApplyWindowInsetsListener((v, n) -> {
            android.graphics.Insets x = n.getInsets(WindowInsets.Type.displayCutout() | WindowInsets.Type.mandatorySystemGestures());
            android.graphics.Insets k = n.getInsets(WindowInsets.Type.displayCutout());
            toque.margens(k.left, k.top, k.right, Math.max(k.bottom, getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT ? x.bottom : 0));
            return n;
        });
        if (android.os.Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::abreMenu);
        some();
        saves = new File(pasta, app.forja.core.Pastas.SAVES);
        tempo = new File(getFilesDir(), "mais-tempo/snes-" + chave);
        abre(jogo, !i.getBooleanExtra(Contrato.RECOMECA, false));
        getSystemService(DisplayManager.class).registerDisplayListener(this, mao);
    }

    @Override public String console() { return "SNES"; }

    private static FrameLayout.LayoutParams cheio() { return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT); }
    int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void abre(String jogo, boolean retoma) {
        saves.mkdirs();
        larga = Snes.larga(Snes.valor(this, chave, Snes.PROPORCAO));
        estados = new Estados(saves, NUCLEOS[larga ? 1 : 0]);
        herda(jogo);
        List<String> o = Snes.nucleo(this, chave);
        String lib = getApplicationInfo().nativeLibraryDir + "/lib" + (larga ? "bsneshd" : "bsnes") + ".so";
        File sis = new File(getFilesDir(), "snes-sistema");
        sis.mkdirs();
        String e = Motor.abre(lib, jogo, sis.getPath(), saves.getPath(), o.toArray(new String[0]));
        if (!e.isEmpty()) { Log.e(TAG, "snes: " + e); Toasts.makeText(this, "Este jogo não abriu: " + e, Toast.LENGTH_LONG).show(); fim = true; finish(); return; }
        aberto = true;
        app.forja.tela.AbertoMais.abriu(this, "snes", chave);
        Motor.porta(1, Integer.parseInt(Snes.valor(this, chave, Snes.PORTA2)));
        aplica();
        trapacas();
        if (retoma && Snes.valor(this, chave, Snes.RETOMA).equals("1")) retoma(jogo);
        desde = System.currentTimeMillis();
        mao.postDelayed(relogio, 1000);
    }

    /** De onde parou. O save do cartucho vale mais quando é mais novo que o ponto: ele veio de outro aparelho ou a pessoa o trocou */
    private void retoma(String jogo) {
        long t = estados.quando(Estados.AUTO), s = srm(jogo).lastModified();
        if (t == 0) return;
        if (s > t + 60_000) { avisa("O save do cartucho é mais novo que o ponto em que você parou, então o jogo abriu por ele"); return; }
        String[] m = {null};
        byte[] b = estados.le(Estados.AUTO, m);
        if (b == null || !Motor.volta(b)) avisa("Não deu para voltar ao ponto exato: " + (m[0] != null ? m[0] : "o núcleo não aceitou") + ". O jogo abriu pelo save dele");
    }

    private File srm(String jogo) { String n = new File(jogo).getName(); int i = n.lastIndexOf('.'); return new File(saves, (i > 0 ? n.substring(0, i) : n) + ".srm"); }

    /** O arquivo do jogo mudou de nome: o save que já existe na pasta segue com ele */
    private void herda(String jogo) {
        File s = srm(jogo);
        if (s.exists()) return;
        File melhor = null; File[] l = saves.listFiles();
        if (l != null) for (File f : l) if (f.isFile() && f.getName().toLowerCase(java.util.Locale.ROOT).matches(".*\\.(srm|sav)") && f.length() > 0 && (melhor == null || f.lastModified() > melhor.lastModified())) melhor = f;
        if (melhor != null) try { Files.copy(melhor.toPath(), s.toPath(), java.nio.file.StandardCopyOption.COPY_ATTRIBUTES); } catch (IOException e) { Log.w(TAG, "save: " + e); }
    }

    void avisa(String s) { Toasts.makeText(this, s, Toast.LENGTH_LONG).show(); }

    // ---- Os ajustes ----

    String valor(Opcoes.Opcao q) { return Snes.valor(this, chave, q); }
    private int num(Opcoes.Opcao q) { try { return Integer.parseInt(valor(q)); } catch (NumberFormatException e) { return 0; } }

    /** Leva os ajustes ao jogo aberto */
    void aplica() {
        if (!aberto) return;
        List<String> o = Snes.nucleo(this, chave);
        for (int i = 0; i + 1 < o.size(); i += 2) if (!o.get(i).startsWith("bsnes_mode7_w") && !o.get(i).equals("bsnes_ppu_fast")) Motor.opcao(o.get(i), o.get(i + 1));   // trocar de modo de tela com o jogo aberto não é seguro
        Motor.imagem(Snes.proporcao(this, chave), num(Snes.INTEIRA), num(Snes.FILTRO), num(Snes.LADOS), num(Snes.CORTE) / 100f, num(Snes.BRILHO) / 100f, num(Snes.COR) / 100f, num(Snes.LINHAS) / 100f, 1);
        Motor.volume(num(Snes.VOLUME) / 100f);
        toque.tamanho = num(Snes.TAMANHO) / 100f; toque.forca = num(Snes.FORCA) / 100f; toque.vibra = num(Snes.VIBRA) == 1;
        toque.arruma();
        mostraToque();
        medidor.setVisibility(num(Snes.MEDIDOR) == 1 ? View.VISIBLE : View.GONE);
    }

    void trapacas() {
        java.util.ArrayList<String> l = new java.util.ArrayList<>();
        for (String s : Snes.opcoes(this).le(chave, "trapacas", "").split("\n")) if (s.startsWith("1|")) for (String c : s.substring(s.lastIndexOf('|') + 1).split("[+\\s]+")) if (!c.isEmpty()) l.add(c);
        Motor.trapacas(l.toArray(new String[0]));
    }

    private boolean temControle() {
        for (int id : InputDevice.getDeviceIds()) { InputDevice d = InputDevice.getDevice(id); if (d != null && !d.isVirtual() && ehControle(d)) return true; }
        return false;
    }
    private static boolean ehControle(InputDevice d) { return (d.getSources() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD && d.hasKeys(KeyEvent.KEYCODE_BUTTON_A)[0]; }
    private void mostraToque() { String v = valor(Snes.TOQUE); toque.setVisibility(v.equals("nao") || v.equals("auto") && temControle() ? View.INVISIBLE : View.VISIBLE); }

    // ---- De segundo em segundo: o tempo jogado, o ponto de volta e a medida do Automático ----

    private int segundos;
    private final Runnable relogio = new Runnable() {
        @Override public void run() {
            if (fim) return;
            mao.postDelayed(this, 1000);
            if (!naFrente || menuAberto) return;
            segundos++;
            if (segundos % 30 == 0) anotaTempo(30_000);
            if (segundos % (DE_TEMPO_EM_TEMPO / 1000) == 0) ponto(false);
            float[] m = Motor.medidas();
            if (medidor.getVisibility() == View.VISIBLE) medidor.setText(String.format(java.util.Locale.getDefault(), "%.0f quadros/s  ·  %.1f ms", m[0], m[1]));
            mede(m[1], 1000f / m[8]);
        }
    };

    /** Automático: o cenário 3D desce um passo quando o jogo ocupa quase todo o tempo do quadro, e sobe um quando sobra muito */
    private void mede(float ms, float quadro) {
        if (Snes.nivel(this, chave) != Qualidade.AUTOMATICO || ms <= 0 || acelerando || segundos < 5) return;
        lentos = ms > quadro * .72f ? lentos + 1 : 0;
        folgados = ms < quadro * .22f ? folgados + 1 : 0;
        String[] v = Snes.MODO7.valores;
        int i = Snes.MODO7.indice(valor(Snes.MODO7)), n = i;
        if (lentos >= 3 && i > 0) n = i - 1;
        else if (folgados >= 40 && i < 5 && Snes.opcoes(this).proprio(chave, "teto") == null) n = i + 1;
        if (n == i) return;
        if (n < i) Snes.opcoes(this).escreve(chave, "teto", v[n]);          // já foi demais uma vez: não sobe de novo sozinho
        Snes.opcoes(this).escreve(chave, "medido", v[n]);
        lentos = folgados = 0;
        Motor.opcao("bsnes_mode7_scale", v[n] + "x");
        Log.i(TAG, "snes automático: cenário 3D " + v[i] + "x para " + v[n] + "x (" + ms + " ms)");
    }

    private void anotaTempo(long ms) {
        disco.execute(() -> {
            try {
                tempo.getParentFile().mkdirs();
                long t = 0;
                try { t = Long.parseLong(new String(Files.readAllBytes(tempo.toPath()), StandardCharsets.UTF_8).trim()); } catch (IOException | NumberFormatException e) { /* a primeira vez */ }
                Files.write(tempo.toPath(), Long.toString(t + ms).getBytes(StandardCharsets.UTF_8));
            } catch (IOException e) { Log.w(TAG, "tempo: " + e); }
        });
    }

    /** Guarda o ponto de onde parou. espera: só volta com ele no disco */
    private void ponto(boolean espera) {
        if (!aberto) return;
        byte[] e = Motor.estado();
        int[] f = Motor.foto();
        float p = Motor.medidas()[3];
        if (espera) estados.guarda(Estados.AUTO, e, f, p); else disco.execute(() -> estados.guarda(Estados.AUTO, e, f, p));
    }

    // ---- A vida da tela ----

    @Override public void surfaceCreated(SurfaceHolder h) { }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int a) {
        if (!aberto) return;
        String e = Motor.janela(h.getSurface(), taxa());
        if (e != null && !e.isEmpty()) avisa(e);
        meu = true;
        if (naFrente && !menuAberto) Motor.pausa(false);
    }
    @Override public void surfaceDestroyed(SurfaceHolder h) { meu = false; if (aberto) Motor.janela(null, 0); }
    private float taxa() { try { return getDisplay().getRefreshRate(); } catch (RuntimeException e) { return 60; } }
    @Override public void onDisplayAdded(int i) { }
    @Override public void onDisplayRemoved(int i) { }
    @Override public void onDisplayChanged(int i) { if (aberto) Motor.taxaDaTela(taxa()); }

    @Override protected void onResume() { super.onResume(); naFrente = true; some(); mostraToque(); if (aberto && meu && !menuAberto) Motor.pausa(false); }
    @Override protected void onPause() {
        super.onPause();
        naFrente = false;
        if (aberto && !fim) { toque.solta(); teclas.clear(); eixos.clear(); junta(); Motor.pausa(true); ponto(true); }   // o Android pode encerrar o app daqui em diante
    }
    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (chave != null && !chave.equals(i.getStringExtra(Contrato.SERIAL)) || i.getBooleanExtra(Contrato.RECOMECA, false)) {
            // outro jogo: este processo é de um só, então ele fecha com tudo guardado e a biblioteca abre o novo
            sai();
        }
    }
    @Override public void onWindowFocusChanged(boolean on) { super.onWindowFocusChanged(on); if (on) some(); }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); some(); if (aberto) Motor.taxaDaTela(taxa()); }

    private void some() {
        WindowInsetsController c = getWindow().getInsetsController();
        if (c == null) return;
        c.hide(WindowInsets.Type.systemBars());
        c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    }

    void sai() {
        if (fim) return;
        fim = true;
        app.forja.tela.AbertoMais.fechou(this, "snes");
        if (aberto) { Motor.pausa(true); ponto(true); aberto = false; Motor.fecha(); }
        finish();
    }
    @Override protected void onDestroy() {
        getSystemService(DisplayManager.class).unregisterDisplayListener(this);
        if (aberto) { aberto = false; Motor.fecha(); }
        disco.shutdown();
        try { disco.awaitTermination(3, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { /* sai assim mesmo */ }
        super.onDestroy();
        if (isFinishing()) { mao.removeCallbacksAndMessages(null); android.os.Process.killProcess(android.os.Process.myPid()); }   // o próximo jogo começa num processo limpo
    }

    // ---- O menu ----

    void abreMenu() {
        if (!aberto || menuAberto) { if (menuAberto) menu.volta(); return; }
        menuAberto = true;
        toque.solta(); teclas.clear(); eixos.clear(); junta();
        Motor.pausa(true);
        menu = new MenuSnes(this);
        menu.mostra();
    }
    void fechouMenu() {
        menuAberto = false;
        aplica();
        some();
        if (naFrente && meu && !fim) Motor.pausa(false);
    }
    boolean estaAcelerando() { return acelerando; }
    void acelera(boolean on) {
        acelerando = on;
        toque.acelerando(on);
        Motor.velocidade(on ? num(Snes.VELOCIDADE) : 1);
        Motor.volume(on ? num(Snes.VOLUME) / 250f : num(Snes.VOLUME) / 100f);
    }
    boolean salva(String nome) { boolean ok = estados.guarda(nome, Motor.estado(), Motor.foto(), Motor.medidas()[3]); return ok; }
    boolean carrega(String nome) {
        String[] m = {null};
        byte[] b = estados.le(nome, m);
        if (b == null) { avisa("Não deu para carregar: " + (m[0] == null ? "não há nada guardado aqui" : m[0])); return false; }
        estados.guarda("antes", Motor.estado(), Motor.foto(), Motor.medidas()[3]);
        return Motor.volta(b);
    }
    /** Fecha e abre de novo, para um ajuste que só vale ao abrir */
    void reabre() {
        Intent i = new Intent(getIntent()).setClassName(getPackageName(), Contrato.REABRE).putExtra(Contrato.ATIVIDADE, JogoSnes.class.getName()).putExtra(Contrato.PROCESSO, ":snes").putExtra(Contrato.RECOMECA, false).putExtra("forja.pediu", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
        sai();
    }

    // ---- Controles ----

    /** Um jogador por controle, na ordem em que cada um aperta o primeiro botão; a tela e o teclado são sempre do jogador 1 */
    private final java.util.ArrayList<Integer> ordem = new java.util.ArrayList<>();
    private int jogador(InputDevice d) {
        if (d == null || !ehControle(d)) return 0;
        int i = ordem.indexOf(d.getId());
        if (i < 0) { ordem.removeIf(x -> InputDevice.getDevice(x) == null); ordem.add(d.getId()); i = ordem.size() - 1; }
        return Math.min(i, 4);
    }

    private int botao(int tecla) {
        boolean letra = valor(Snes.TROCA).equals("letra");
        switch (tecla) {
            case KeyEvent.KEYCODE_BUTTON_A: return letra ? Toque.A : Toque.B;
            case KeyEvent.KEYCODE_BUTTON_B: return letra ? Toque.B : Toque.A;
            case KeyEvent.KEYCODE_BUTTON_X: return letra ? Toque.X : Toque.Y;
            case KeyEvent.KEYCODE_BUTTON_Y: return letra ? Toque.Y : Toque.X;
            case KeyEvent.KEYCODE_BUTTON_L1: case KeyEvent.KEYCODE_Q: return Toque.L;
            case KeyEvent.KEYCODE_BUTTON_R1: case KeyEvent.KEYCODE_W: return Toque.R;
            case KeyEvent.KEYCODE_BUTTON_SELECT: case KeyEvent.KEYCODE_SHIFT_RIGHT: return Toque.SELECT;
            case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_ENTER: return Toque.START;
            case KeyEvent.KEYCODE_DPAD_UP: return Toque.CIMA;
            case KeyEvent.KEYCODE_DPAD_DOWN: return Toque.BAIXO;
            case KeyEvent.KEYCODE_DPAD_LEFT: return Toque.ESQ;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return Toque.DIR;
            case KeyEvent.KEYCODE_Z: return Toque.B;
            case KeyEvent.KEYCODE_X: return Toque.A;
            case KeyEvent.KEYCODE_A: return Toque.Y;
            case KeyEvent.KEYCODE_S: return Toque.X;
            default: return -1;
        }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (!aberto || menuAberto) return super.dispatchKeyEvent(e);
        int k = e.getKeyCode();
        boolean baixo = e.getAction() == KeyEvent.ACTION_DOWN;
        if (k == KeyEvent.KEYCODE_BUTTON_MODE || k == KeyEvent.KEYCODE_BUTTON_THUMBL || k == KeyEvent.KEYCODE_ESCAPE) { if (baixo && e.getRepeatCount() == 0) abreMenu(); return true; }
        if (k == KeyEvent.KEYCODE_BUTTON_R2 || k == KeyEvent.KEYCODE_BUTTON_THUMBR) { if (baixo && e.getRepeatCount() == 0) acelera(!acelerando); return true; }
        int b = botao(k);
        if (b < 0) return super.dispatchKeyEvent(e);
        int j = jogador(e.getDevice()), v = teclas.get(j);
        teclas.put(j, baixo ? v | 1 << b : v & ~(1 << b));
        junta();
        return true;
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (!aberto || menuAberto || (e.getSource() & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK) return super.dispatchGenericMotionEvent(e);
        float x = e.getAxisValue(MotionEvent.AXIS_HAT_X), y = e.getAxisValue(MotionEvent.AXIS_HAT_Y), ax = e.getAxisValue(MotionEvent.AXIS_X), ay = e.getAxisValue(MotionEvent.AXIS_Y);
        if (ax * ax + ay * ay > .2f) { float q = (float) Math.hypot(ax, ay); if (Math.abs(ax / q) > .38f) x = Math.signum(ax); if (Math.abs(ay / q) > .38f) y = Math.signum(ay); }
        int b = (x < -.5f ? 1 << Toque.ESQ : x > .5f ? 1 << Toque.DIR : 0) | (y < -.5f ? 1 << Toque.CIMA : y > .5f ? 1 << Toque.BAIXO : 0);
        eixos.put(jogador(e.getDevice()), b);
        junta();
        return true;
    }

    private void junta() { if (aberto) for (int j = 0; j < 5; j++) Motor.botoes(j, teclas.get(j) | eixos.get(j) | (j == 0 ? toques : 0)); }

    // O mouse do Super Nintendo: o dedo que arrasta fora dos botões move, um toque curto clica, dois dedos fazem o botão direito
    private float ux, uy; private long quandoTocou; private boolean arrastou;
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (aberto && !menuAberto && valor(Snes.PORTA2).equals("2")) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: ux = e.getX(); uy = e.getY(); quandoTocou = e.getEventTime(); arrastou = false; break;
                case MotionEvent.ACTION_MOVE: {
                    int dx = Math.round((e.getX() - ux) / dp(2)), dy = Math.round((e.getY() - uy) / dp(2));
                    if (dx != 0 || dy != 0) { ux = e.getX(); uy = e.getY(); arrastou = true; Motor.mouse(dx, dy, 0); }
                    break;
                }
                case MotionEvent.ACTION_POINTER_DOWN: Motor.mouse(0, 0, 2); mao.postDelayed(() -> Motor.mouse(0, 0, 0), 90); arrastou = true; break;
                case MotionEvent.ACTION_UP: if (!arrastou && e.getEventTime() - quandoTocou < 250) { Motor.mouse(0, 0, 1); mao.postDelayed(() -> Motor.mouse(0, 0, 0), 90); } break;
            }
        }
        return super.dispatchTouchEvent(e);
    }
}
