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
import app.forja.core.controle.Controles;
import app.forja.tela.Opcoes;
import app.forja.tela.Mais;
import app.forja.tela.Velocidade;
import dev.peanuts.app.Qualidade;
import dev.peanuts.ui.Toasts;

/** Um jogo de Super Nintendo ou Nintendo 64 na tela: abre de onde parou, guarda o ponto sozinho, e leva os botões da tela e dos controles ao núcleo */
abstract class JogoRetro extends Activity implements app.forja.tela.Ajuda.DeConsole, SurfaceHolder.Callback, DisplayManager.DisplayListener {
    private static final String TAG = "Forja";
    private static final long DE_TEMPO_EM_TEMPO = 45_000;

    // ---- O que cada console diz de si ----
    abstract Mais m();
    /** "snes", "n64" */
    abstract String processo();
    abstract Toque.Desenho desenho();
    /** O arquivo do núcleo, sem lib e sem .so, e a marca que vai nos pontos salvos: um ponto só vale no núcleo que o fez */
    abstract String[] nucleo();
    abstract List<String> opcoes(File jogo, File pasta);
    /** Se esta opção do núcleo pode mudar com o jogo aberto */
    abstract boolean aoVivo(String opcao);
    /** O núcleo já abriu o jogo */
    void abriu() { }
    /** De segundo em segundo: ms por quadro, quanto dura um quadro, quadros por segundo */
    void mede(float ms, float quadro, float fps) { }
    /** O botão do núcleo para uma tecla do controle ou do teclado, -1 nenhum */
    abstract int botao(int tecla);
    /** Mudar isto troca de núcleo, e o ponto de onde parou se perde */
    boolean trocaNucleo(Opcoes.Opcao q, String antes, String depois) { return false; }
    /** O tamanho mais alto do filtro que não serve aqui, a segunda entrada, trapaças: o que o menu mostra a mais */
    String ajudaTrapacas() { return null; }
    boolean mouse() { return false; }
    /** Quantos controles este console aceita ao mesmo tempo */
    int jogadores() { return 4; }
    /** Um controle ou um celular ligou ou desligou */
    void controles() { }
    /** Os botões do celular (app.forja.core.celular.Recado) e os do núcleo, e o desenho que aparece nele */
    abstract int[][] botoesDoCelular();
    abstract int desenhoDoCelular();
    /** O direcional de toque do celular, na linha da tela; x para a direita, y para cima */
    void alavancaDoCelular(int j, float x, float y) { }

    final Handler mao = new Handler(Looper.getMainLooper());
    private final ExecutorService disco = Executors.newSingleThreadExecutor();
    SurfaceView video; Toque toque; Estados estados; String chave, nome;
    private TextView medidor;
    private MenuRetro menu;
    private boolean aberto, acelerando, menuAberto, naFrente, fim, meu;
    private File tempo, saves;
    private int toques;
    private final SparseIntArray teclas = new SparseIntArray(), eixos = new SparseIntArray();
    private long desde;
    int lentos, folgados;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent i = getIntent();
        String jogo = i.getStringExtra(Contrato.JOGO);
        chave = i.getStringExtra(Contrato.SERIAL); nome = i.getStringExtra(Contrato.NOME);
        String pasta = i.getStringExtra(Contrato.PASTA);
        if (jogo == null || chave == null || pasta == null) { finish(); return; }
        Controles.comeca(this, jogadores());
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
        toque = new Toque(this, desenho(), bits -> { toques = bits; junta(); }, this::abreMenu, this::acelera);
        f.addView(toque, cheio());
        medidor = new TextView(this);
        medidor.setTextColor(0xFFEAF4FF); medidor.setTextSize(12); medidor.setShadowLayer(4, 0, 0, Color.BLACK);
        medidor.setPadding(dp(12), dp(8), dp(12), dp(8));
        f.addView(medidor, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START));
        app.forja.tela.Abertura abertura = new app.forja.tela.Abertura(this, i.getStringExtra(Contrato.CAPA), nome, "Abrindo o jogo");
        f.addView(abertura, cheio());
        mostrou(abertura, 0);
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
        tempo = new File(getFilesDir(), "mais-tempo/" + processo() + "-" + chave);
        abre(jogo, !i.getBooleanExtra(Contrato.RECOMECA, false));
        getSystemService(DisplayManager.class).registerDisplayListener(this, mao);
        Motor.aoVibrar = (j, forca) -> mao.post(() -> treme(j, forca));
        getSystemService(android.hardware.input.InputManager.class).registerInputDeviceListener(aparelhos, mao);
    }

    /** A tela de abertura sai na primeira imagem do jogo; se ela não vier em dez segundos, sai do mesmo jeito, para nada ficar escondido */
    private void mostrou(app.forja.tela.Abertura v, int vez) {
        mao.postDelayed(() -> { if (fim) return; if (vez > 200 || aberto && meu && Motor.medidas()[6] > 0) v.some(); else mostrou(v, vez + 1); }, 50);
    }

    /** O Voltar de quem não usa o gesto novo do Android: sem isto, ele fecharia o jogo */
    @Override public void onBackPressed() { abreMenu(); }

    /** O tremor do jogo: no controle daquele jogador, senão no aparelho */
    private void treme(int j, int forca) {
        android.os.Vibrator v = null;
        InputDevice d = Controles.em(j);
        if (d != null) v = d.getVibratorManager().getDefaultVibrator();
        if ((v == null || !v.hasVibrator()) && j == 0 && num("vibra") == 1) v = getSystemService(android.os.VibratorManager.class).getDefaultVibrator();
        if (v == null || !v.hasVibrator()) return;
        if (forca <= 0 || !naFrente || menuAberto) v.cancel(); else v.vibrate(android.os.VibrationEffect.createOneShot(1500, v.hasAmplitudeControl() ? Math.max(40, forca >> 8) : android.os.VibrationEffect.DEFAULT_AMPLITUDE));
    }

    @Override public final String console() { return processo().equals("n64") ? "N64" : "SNES"; }

    private static FrameLayout.LayoutParams cheio() { return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT); }
    int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void abre(String jogo, boolean retoma) {
        saves.mkdirs();
        String[] n = nucleo();
        estados = new Estados(saves, n[1]);
        herda(jogo);
        List<String> o = opcoes(new File(jogo), saves.getParentFile());
        String lib = getApplicationInfo().nativeLibraryDir + "/lib" + n[0] + ".so";
        File sis = new File(getFilesDir(), processo() + "-sistema");
        sis.mkdirs();
        String e = Motor.abre(lib, jogo, sis.getPath(), saves.getPath(), o.toArray(new String[0]));
        if (!e.isEmpty()) { Log.e(TAG, processo() + ": " + e); Toasts.makeText(this, "Este jogo não abriu: " + e, Toast.LENGTH_LONG).show(); fim = true; finish(); return; }
        aberto = true;
        app.forja.tela.AbertoMais.abriu(this, processo(), chave);
        abriu();
        aplica();
        trapacas();
        estados.gira();
        celularMudou();
        if (retoma && v("retoma", "1").equals("1")) retoma(jogo);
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
        if (b == null || !Motor.volta(b)) { retomou = false; avisa("Não deu para voltar ao ponto exato: " + (m[0] != null ? m[0] : "o núcleo não aceitou") + ". O jogo abriu pelo save dele"); } else retomou = true;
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

    String valor(Opcoes.Opcao q) { return m().valor(this, chave, q); }
    Opcoes.Opcao op(String k) { for (Opcoes.Opcao q : m().lista()) if (q.chave.equals(k)) return q; return null; }
    String v(String k, String padrao) { Opcoes.Opcao q = op(k); return q == null ? padrao : valor(q); }
    int num(String k) { try { return Integer.parseInt(v(k, "0")); } catch (NumberFormatException e) { return 0; } }

    /** Largura dividida por altura para a tela: 0 a do console, -1 a tela inteira */
    private float proporcao() {
        switch (v("proporcao", "tv")) {
            case "8:7": return 8f / 7;
            case "16:10": return 1.6f;
            case "16:9": return 16f / 9;
            case "cheia": return -1;
            case "livre": try { return Math.max(.8f, Math.min(2.6f, Integer.parseInt(m().opcoes(this).le(chave, "livre", "133")) / 100f)); } catch (NumberFormatException e) { return 0; }
            default: return 0;
        }
    }

    /** Leva os ajustes ao jogo aberto */
    void aplica() {
        if (!aberto) return;
        List<String> o = opcoes(new File(getIntent().getStringExtra(Contrato.JOGO)), saves.getParentFile());
        for (int i = 0; i + 1 < o.size(); i += 2) if (aoVivo(o.get(i))) Motor.opcao(o.get(i), o.get(i + 1));
        Motor.imagem(proporcao(), num("inteira"), num("filtro"), num("lados"), num("corte") / 100f, num("brilho") / 100f, num("cor") / 100f, num("linhas") / 100f, 1);
        ritmo();
        toque.tamanho = num("tamanho") / 100f; toque.forca = num("forca") / 100f; toque.vibra = num("vibra") == 1;
        toque.arruma();
        mostraToque();
        medidor.setVisibility(num("medidor") == 1 ? View.VISIBLE : View.GONE);
    }

    void trapacas() {
        java.util.ArrayList<String> l = new java.util.ArrayList<>();
        for (String s : m().opcoes(this).le(chave, "trapacas", "").split("\n")) if (s.startsWith("1|")) for (String c : s.substring(s.lastIndexOf('|') + 1).split(separaTrapacas())) if (!c.isEmpty()) l.add(c);
        Motor.trapacas(l.toArray(new String[0]));
    }

    /** Como os pedaços de um código se separam; "" manda o código inteiro */
    String separaTrapacas() { return "[+\\s]+"; }

    private boolean temControle() {
        for (int id : InputDevice.getDeviceIds()) { InputDevice d = InputDevice.getDevice(id); if (Controles.ehControle(d) && d.isExternal()) return true; }
        for (boolean b : comFone) if (b) return true;
        return Controles.quantos() > 0;
    }
    private void mostraToque() { String v = v("toque", "auto"); toque.setVisibility(v.equals("nao") || v.equals("auto") && temControle() ? View.INVISIBLE : View.VISIBLE); }

    // ---- De segundo em segundo: o tempo jogado, o ponto de volta e a medida do Automático ----

    int segundos;
    // ---- O celular como controle: o jogador de cada um é o do lugar dele, e a pessoa liga e desliga no menu ----

    private app.forja.movimento.CenaCelular cena;
    private app.forja.tela.ComCelular.Escolha celular;
    private final int[] fones = new int[5];
    private final boolean[] comFone = new boolean[5];
    final app.forja.core.Pastas.Console qual() { return processo().equals("n64") ? app.forja.core.Pastas.Console.N64 : app.forja.core.Pastas.Console.SNES; }

    private final app.forja.movimento.Console fone = new app.forja.movimento.Console() {
        private final float[][] antes2 = new float[4][2];
        @Override public void manda(app.forja.core.celular.Celulares j, long nanos) { }
        @Override public boolean getNaHora() { return true; }   // um botão que chega vai já ao jogo
        @Override public int desenho() { return desenhoDoCelular(); }
        @Override public void ligados(boolean[] l) { mao.post(() -> { java.util.Arrays.fill(comFone, false); System.arraycopy(l, 0, comFone, 0, l.length); controles(); mostraToque(); }); }
        @Override public void celular(int j, int antes, int agora, float x, float y, float x2, float y2) {
            if (antes != agora) {
                int b = 0;
                for (int[] q : botoesDoCelular()) if ((agora & q[0]) != 0) b |= 1 << q[1];
                int v = b;
                mao.post(() -> { fones[j] = v; junta(); });
            }
            if (x != antes2[j][0] || y != antes2[j][1]) { antes2[j][0] = x; antes2[j][1] = y; mao.post(() -> { if (aberto) alavancaDoCelular(j, x, y); }); }
        }
    };

    /** O jogo abriu, ou a escolha mudou no menu: a cena de antes sai, e a de agora entra */
    void celularMudou() {
        if (cena != null) { cena.fecha(); cena = null; }
        celular = app.forja.tela.ComCelular.escolha(this, qual(), chave, nome);
        java.util.Arrays.fill(comFone, false);
        larga();
        if (celular != null) {
            Log.i(TAG, "celular: " + processo() + ", " + celular.pessoas + " com celular, controle " + (celular.ajuda ? "ajuda" : "outro jogador"));
            cena = new app.forja.movimento.CenaCelular(this, celular, nome == null ? "" : nome, fone);
            cena.menu(menuAberto);
            if (naFrente) cena.volta();
        }
        controles(); mostraToque();
    }
    /** Quantos jogadores há agora, com controle ou com celular */
    int quantosJogam() {
        int n = Controles.quantos(), f = 0;
        for (boolean b : comFone) if (b) f++;
        return celular == null ? n : celular.ajuda ? Math.max(n, f) : n == 0 ? f : n + celular.pessoas;
    }

    private final Runnable relogio = new Runnable() {
        @Override public void run() {
            if (fim) return;
            mao.postDelayed(this, 1000);
            if (!naFrente || menuAberto) return;
            segundos++;
            if (segundos % 30 == 0) anotaTempo(30_000);
            if (segundos % (DE_TEMPO_EM_TEMPO / 1000) == 0) ponto(false);
            float[] m = Motor.medidas();
            if (medidor.getVisibility() == View.VISIBLE) medidor.setText(String.format(java.util.Locale.getDefault(), "%.0f quadros/s  ·  %.1f ms", m[0], m[1]) + (rapidez() == Velocidade.NORMAL && !acelerando || m[8] <= 0 ? "" : "  ·  " + Math.round(m[0] / m[8] * 100) + "%"));
            if (segundos % 10 == 0 && m[8] > 0) Log.i(TAG, processo() + " " + chave + ": velocidade " + (acelerando ? "do avanço rápido" : rapidez() + "%") + ", fez " + Math.round(m[0] / m[8] * 100) + "%, faltas de som " + Math.round(m[2]));
            if (m().nivel(JogoRetro.this, chave) == Qualidade.AUTOMATICO && m[1] > 0 && !acelerando) mede(m[1], 1000f / m[8] / Math.min(1.5f, rapidez() / 100f), m[0]);   // o tempo que um quadro tem na velocidade deste jogo; acima de 150% a imagem não é sacrificada para chegar lá
        }
    };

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

    private boolean retomou;
    /** Uma abertura do zero só troca o ponto que já existe depois de um minuto: uma olhada rápida não apaga onde a pessoa parou */
    private boolean podeGuardar() { return retomou || segundos >= 60 || estados.quando(Estados.AUTO) == 0; }

    /** Guarda o ponto de onde parou. espera: só volta com ele no disco */
    private void ponto(boolean espera) {
        if (!aberto || !podeGuardar()) return;
        retomou = true;   // daqui em diante o ponto guardado é o desta abertura, e os próximos sempre o trocam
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

    @Override protected void onResume() { super.onResume(); naFrente = true; some(); mostraToque(); if (cena != null) cena.volta(); if (aberto && meu && !menuAberto) Motor.pausa(false); }
    @Override protected void onPause() {
        super.onPause();
        naFrente = false;
        if (cena != null) cena.para();
        if (aberto && !fim) { larga(); Motor.pausa(true); ponto(true); }   // o Android pode encerrar o app daqui em diante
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
        if (cena != null) { cena.fecha(); cena = null; }
        app.forja.tela.AbertoMais.fechou(this, processo());
        if (aberto) { Motor.pausa(true); ponto(true); aberto = false; Motor.fecha(); }
        finish();
    }
    @Override protected void onDestroy() {
        getSystemService(android.hardware.input.InputManager.class).unregisterInputDeviceListener(aparelhos);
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
        if (cena != null) cena.menu(true);
        larga();
        Motor.pausa(true);
        menu = new MenuRetro(this);
        menu.mostra();
    }
    void fechouMenu() {
        menuAberto = false;
        if (cena != null) cena.menu(false);
        aplica();
        some();
        if (naFrente && meu && !fim) Motor.pausa(false);
    }
    boolean estaAcelerando() { return acelerando; }
    void acelera(boolean on) {
        acelerando = on;
        toque.acelerando(on);
        ritmo();
    }
    /** A velocidade deste jogo, em porcento. O avanço rápido, enquanto está ligado, multiplica por cima dela */
    int rapidez() { return Velocidade.de(this, m(), chave); }
    void rapidez(int v) { Velocidade.poe(this, m(), chave, v); if (aberto) ritmo(); }
    private void ritmo() {
        Motor.velocidade(rapidez() / 100f * (acelerando ? num("velocidade") : 1));   // 0 é sem limite
        Motor.volume(num("volume") / (acelerando ? 250f : 100f));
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
        Intent i = new Intent(getIntent()).setClassName(getPackageName(), Contrato.REABRE).putExtra(Contrato.ATIVIDADE, getClass().getName()).putExtra(Contrato.PROCESSO, ":" + processo()).putExtra(Contrato.RECOMECA, false).putExtra("forja.pediu", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
        sai();
    }

    // ---- Controles ----

    /** Um jogador por controle, na mesma ordem em todos os consoles; a tela e o teclado são sempre do jogador 1 */
    private int jogador(InputDevice d) {
        int v = d == null ? -1 : Controles.vaga(d.getId());
        if (v >= 0 && celular != null && !celular.ajuda) v += celular.pessoas;   // os lugares da frente são dos celulares
        return Math.max(0, Math.min(4, v));
    }
    private final android.hardware.input.InputManager.InputDeviceListener aparelhos = new android.hardware.input.InputManager.InputDeviceListener() {
        @Override public void onInputDeviceAdded(int id) {
            boolean tinha = Controles.quantos() > 0;
            int j = Controles.entrou(id);
            if (j < 0) return;
            controles(); mostraToque();
            InputDevice d = InputDevice.getDevice(id);
            if (d != null && (j > 0 || tinha)) avisa("Jogador " + (j + 1) + ": " + d.getName());
        }
        @Override public void onInputDeviceRemoved(int id) {
            Controles.saiu(id);
            int frente = celular != null && !celular.ajuda ? celular.pessoas : 0;
            for (int j = 0; j < jogadores(); j++) if (j < frente || Controles.em(j - frente) == null) {   // nenhum botão fica preso no controle que caiu
                teclas.delete(j); eixos.delete(j); if (aberto) Motor.eixos(j, 0, 0, 0, 0); }
            junta(); controles(); mostraToque();
        }
        @Override public void onInputDeviceChanged(int id) { }
    };

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (!aberto || menuAberto) return super.dispatchKeyEvent(e);
        if (Controles.troca(e, this::dispatchKeyEvent, this::dispatchGenericMotionEvent)) return true;
        int k = e.getKeyCode();
        boolean baixo = e.getAction() == KeyEvent.ACTION_DOWN;
        if (k == KeyEvent.KEYCODE_BUTTON_MODE || k == KeyEvent.KEYCODE_BUTTON_THUMBL || k == KeyEvent.KEYCODE_ESCAPE) { if (baixo && e.getRepeatCount() == 0) abreMenu(); return true; }
        if (k == KeyEvent.KEYCODE_BUTTON_THUMBR || k == KeyEvent.KEYCODE_BUTTON_R2 && botao(k) < 0) { if (baixo && e.getRepeatCount() == 0) acelera(!acelerando); return true; }
        int b = botao(k);
        if (b < 0) return super.dispatchKeyEvent(e);
        int j = jogador(e.getDevice()), v = teclas.get(j);
        teclas.put(j, baixo ? v | 1 << b : v & ~(1 << b));
        junta();
        return true;
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (!aberto || menuAberto || (e.getSource() & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK) return super.dispatchGenericMotionEvent(e);
        if (Controles.troca(e, this::dispatchKeyEvent, this::dispatchGenericMotionEvent)) return true;
        int j = jogador(e.getDevice());
        eixos.put(j, analogico(j, e));
        junta();
        return true;
    }
    /** Os botões que os eixos apertam. No Super Nintendo o analógico é o direcional */
    int analogico(int j, MotionEvent e) {
        float x = e.getAxisValue(MotionEvent.AXIS_HAT_X), y = e.getAxisValue(MotionEvent.AXIS_HAT_Y), ax = e.getAxisValue(MotionEvent.AXIS_X), ay = e.getAxisValue(MotionEvent.AXIS_Y);
        if (ax * ax + ay * ay > .2f) { float q = (float) Math.hypot(ax, ay); if (Math.abs(ax / q) > .38f) x = Math.signum(ax); if (Math.abs(ay / q) > .38f) y = Math.signum(ay); }
        return hat(x, y);
    }
    static int hat(float x, float y) { return (x < -.5f ? 1 << Toque.ESQ : x > .5f ? 1 << Toque.DIR : 0) | (y < -.5f ? 1 << Toque.CIMA : y > .5f ? 1 << Toque.BAIXO : 0); }

    /** Nenhum botão fica preso ao sair da frente */
    void larga() { toque.solta(); teclas.clear(); eixos.clear(); java.util.Arrays.fill(fones, 0); junta(); for (int j = 0; j < 5; j++) Motor.eixos(j, 0, 0, 0, 0); }

    private void junta() { if (aberto) for (int j = 0; j < 5; j++) Motor.botoes(j, teclas.get(j) | eixos.get(j) | fones[j] | (j == 0 ? toques : 0)); }

    // O mouse do Super Nintendo: o dedo que arrasta fora dos botões move, um toque curto clica, dois dedos fazem o botão direito
    private float ux, uy; private long quandoTocou; private boolean arrastou;
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (aberto && !menuAberto && mouse()) {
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
