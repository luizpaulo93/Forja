// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.funcao;

import android.app.Activity;
import android.os.Bundle;
import android.os.Process;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import app.forja.core.Funcao;
import app.forja.tela.Abertura;
import app.forja.tela.ComCelular;
import app.forja.tela.Funcoes;
import app.forja.tela.Forja;
import dalvik.system.DexClassLoader;
import dev.peanuts.ui.Sheet;

/** Um jogo de Switch aberto pela função que a pessoa adicionou, num processo só dele: se a função cair, a biblioteca continua de pé */
public final class JogoReserva extends Activity {
    private Emulador emulador;
    private FrameLayout tela;
    private String titulo;
    private boolean fechou;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(null);   // o emulador não sabe voltar de um estado guardado pelo Android: abre de novo
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        tela = new FrameLayout(this);
        tela.setBackgroundColor(0xFF000000);
        tela.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        WindowManager.LayoutParams w = getWindow().getAttributes(); w.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS; getWindow().setAttributes(w);   // a tela toda, sem a faixa preta da câmera
        setContentView(tela);
        titulo = getIntent().getStringExtra("titulo");
        String marca = getIntent().getStringExtra("funcao");
        if (titulo == null || marca == null) { finish(); return; }
        new Thread(() -> {
            Funcao f = null; Object o = null; Throwable e = null;
            try {
                abreArquivos();
                if (parar) return;   // a pessoa saiu enquanto o arquivo abria
                Funcoes.aberto(this, titulo);   // some quando o jogo fecha por bem: se ficar, a função caiu
                f = Funcoes.confere(this, marca);   // outra vez, neste processo, da assinatura a cada arquivo
                if (f == null) throw new IllegalStateException("A função mudou no aparelho e não confere mais. Ponha o ZIP de novo na pasta.");
                ClassLoader l = new DexClassLoader(new File(f.pasta, Funcao.CODIGO).getPath(), null, new File(f.pasta, "lib/" + f.abi).getPath(), getClassLoader());
                o = l.loadClass(f.classe).getDeclaredConstructor().newInstance();
                if (!(o instanceof Emulador)) throw new IllegalStateException("A função não é um emulador que este Forja conheça.");
            } catch (Throwable t) { e = t; }
            Object pronto = o; Throwable erro = e;
            runOnUiThread(() -> comeca((Emulador) (erro == null ? pronto : null), erro));
        }, "funcao").start();
    }

    // ---- .nsz e .xcz: a função lê o jogo sem compactar ----

    private File base; private List<File> atualizacoes, dlcs;
    private final Object abrindo = new Object();
    private volatile boolean parar;
    private Abertura espera;
    private void abreArquivos() throws IOException {
        base = arquivo("base"); atualizacoes = arquivos("atualizacoes"); dlcs = arquivos("dlcs");
        List<File> l = new ArrayList<>(), faltam = new ArrayList<>();
        l.add(base); l.addAll(atualizacoes); l.addAll(dlcs);
        for (File x : l) if (Abertos.pronto(this, x) == null) faltam.add(x);
        if (!faltam.isEmpty()) synchronized (abrindo) {
            long tudo = 0; for (File x : faltam) tudo += Abertos.tamanho(x);
            long total = Math.max(1, tudo), antes = 0; int[] visto = {-1};
            runOnUiThread(() -> { if (!isFinishing()) tela.addView(espera = new Abertura(this, null, getIntent().getStringExtra("nome"), ABRINDO), new FrameLayout.LayoutParams(-1, -1)); });
            for (File x : faltam) {
                long ate = antes;
                antes += Abertos.abre(this, x, (q, feito, t) -> {
                    int p = (int) ((ate + feito) * 100 / total);
                    if (p != visto[0]) { visto[0] = p; runOnUiThread(() -> { if (espera != null) espera.anda(ABRINDO + ": " + p + " %\nSó na primeira vez. Deixe esta tela aberta", p); }); }
                }, () -> parar).length();
            }
        }
        base = Abertos.pronto(this, base); atualizacoes = prontos(atualizacoes); dlcs = prontos(dlcs);
    }
    private static final String ABRINDO = "Abrindo o arquivo compactado";
    private List<File> prontos(List<File> l) { List<File> r = new ArrayList<>(); for (File x : l) r.add(Abertos.pronto(this, x)); return r; }

    private CelularReserva celular;
    private boolean naFrente;
    private void comeca(Emulador e, Throwable erro) {
        if (isFinishing() || isDestroyed()) return;
        if (espera != null) { espera.some(); espera = null; }
        if (erro != null) { falhou(erro); return; }
        emulador = e;
        try {
            if (e.comCelular()) celular = new CelularReserva(this, e, titulo, getIntent().getStringExtra("nome"));
            e.abre(this, tela, jogo());
            if (celular != null) { celular.muda(); if (naFrente) celular.volta(); }
            else if (ComCelular.escolha(this, app.forja.core.Pastas.Console.SWITCH, titulo, getIntent().getStringExtra("nome")) != null) dev.peanuts.ui.Toasts.makeText(this, "Para jogar com o celular, ponha o ZIP novo do emulador em Adicionar funções", android.widget.Toast.LENGTH_LONG).show();
        } catch (Throwable t) { falhou(t); }
    }
    private Emulador.Jogo jogo() {
        File saves = new File(Funcoes.saves(this), titulo.toUpperCase(java.util.Locale.ROOT)), dados = new File(getFilesDir(), "funcoes-dados/app");
        saves.mkdirs(); dados.mkdirs();
        return new Emulador.Jogo(titulo, getIntent().getStringExtra("nome"), base, atualizacoes, dlcs, arquivo("chaves"), arquivo("firmware"), saves, dados, m -> runOnUiThread(() -> { if (emulador != null && !isFinishing() && !isDestroyed()) falhou(new Exception(m)); }), celular);
    }
    private File arquivo(String n) { String s = getIntent().getStringExtra(n); return s == null ? null : new File(s); }
    private List<File> arquivos(String n) { List<File> l = new ArrayList<>(); ArrayList<String> s = getIntent().getStringArrayListExtra(n); if (s != null) for (String x : s) l.add(new File(x)); return l; }

    private void falhou(Throwable t) {
        Log.w("Forja", "função: " + t, t);
        String anotou = emulador == null ? "" : Funcoes.registro(this);   // sem ela ter começado, o registro é de outro jogo
        if (celular != null) celular.para();
        celular = null; emulador = null;
        Funcoes.fechado(this);
        String m = t.getMessage();
        new Sheet(this).setTitle("Este jogo não abriu").setMessage((m == null || m.isEmpty() || t instanceof LinkageError || t instanceof ReflectiveOperationException ? "A função não funcionou neste aparelho." : m) + anotou)
                .setPositiveButton("Voltar", null).setOnDismissListener(d -> finish()).show();
    }

    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        if (!f) return;
        getWindow().setDecorFitsSystemWindows(false);
        WindowInsetsController c = getWindow().getInsetsController();
        if (c != null) { c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE); c.hide(WindowInsets.Type.systemBars()); }
    }
    @Override protected void onPause() { super.onPause(); naFrente = false; if (celular != null) celular.para(); if (emulador != null) emulador.pausa(); }
    @Override protected void onResume() { super.onResume(); if (emulador != null) emulador.volta(); naFrente = true; if (celular != null) celular.volta(); }
    @Override public boolean dispatchKeyEvent(KeyEvent e) { return e.getKeyCode() != KeyEvent.KEYCODE_BACK && emulador != null && emulador.botao(e) || super.dispatchKeyEvent(e); }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) { return emulador != null && emulador.eixo(e) || super.dispatchGenericMotionEvent(e); }
    @Override public void onBackPressed() {
        if (emulador == null) { finish(); return; }
        new Sheet(this).setTitle("Sair do jogo?").setMessage("Salve antes pelo menu do próprio jogo.").setPositiveButton("Sair", (d, w) -> finish()).setNegativeButton("Continuar", null).show();
    }
    @Override public void finish() { fecha(); super.finish(); }
    @Override protected void onDestroy() {
        fecha();
        super.onDestroy();
        Thread t = new Thread(() -> { synchronized (abrindo) { } });   // a cópia pela metade sai antes de o processo acabar
        t.start();
        try { t.join(3000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        if (!isChangingConfigurations()) Process.killProcess(Process.myPid());   // o próximo jogo começa limpo
    }
    private void fecha() {
        if (fechou) return;
        fechou = parar = true;
        if (celular != null) celular.para();
        celular = null;
        try { if (emulador != null) emulador.fecha(); } catch (RuntimeException | LinkageError e) { Log.w("Forja", "função, ao fechar: " + e); }
        emulador = null;
        Funcoes.fechado(this);
    }
}
