// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.prova;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.io.File;
import java.nio.file.Files;

import app.forja.funcao.Emulador;

/** Uma função de mentira, para o teste do encaixe: uma cor feita por código nativo, um contador no lugar do save e dois jeitos de dar errado. Não é um emulador */
public final class Prova implements Emulador, SurfaceHolder.Callback {
    static { System.loadLibrary("prova"); }
    private static native void pinta(Surface s, int quadro, boolean toque);
    private static native void trava();

    private final Handler relogio = new Handler(Looper.getMainLooper());
    private SurfaceHolder onde; private TextView diz; private String texto;
    private int quadros; private boolean toque, parado;

    @Override public void abre(Activity a, FrameLayout tela, Jogo j) throws Exception {
        if (j.nome.contains("Erro")) throw new Exception("Este jogo pede uma atualização que não está na pasta.");
        File f = new File(j.saves, "user/vezes.txt"); f.getParentFile().mkdirs();
        Files.write(new File(j.dados, "registro.txt").toPath(), ("prova de " + j.nome).getBytes());
        int vezes = f.isFile() ? Integer.parseInt(new String(Files.readAllBytes(f.toPath())).trim()) : 0;
        Files.write(f.toPath(), String.valueOf(vezes + 1).getBytes());
        texto = "Prova de " + j.nome + "\n" + j.titulo + ", " + (j.base.length() >> 10) + " KB, " + j.atualizacoes.size() + " atualização\nchaves: " + (j.chaves != null && j.chaves.canRead() ? "sim" : "não") + ", firmware: " + (j.firmware != null && j.firmware.exists() ? "sim" : "não") + "\nvez " + (vezes + 1);
        android.util.Log.i("ForjaProva", texto.replace('\n', ';'));
        SurfaceView v = new SurfaceView(a);
        v.getHolder().addCallback(this);
        v.setOnTouchListener((x, e) -> { toque = e.getActionMasked() != MotionEvent.ACTION_UP; return true; });
        tela.addView(v, new FrameLayout.LayoutParams(-1, -1));
        diz = new TextView(a); diz.setTextSize(22); diz.setTextColor(0xFFFFFFFF); diz.setPadding(60, 60, 60, 60);
        tela.addView(diz);
        if (j.nome.contains("Trava")) relogio.postDelayed(Prova::trava, 2500);
        passo.run();
        prioridade();
    }
    /** O Android deixa um processo de app dar a uma linha sua a prioridade do que desenha a tela, e ler o nome das linhas: é disso que uma função de verdade precisa */
    private static void prioridade() {
        int[] qual = {0};
        Thread t = new Thread(() -> { synchronized (qual) { qual[0] = android.os.Process.myTid(); qual.notifyAll(); } try { Thread.sleep(1500); } catch (InterruptedException e) { } }, "ForjaProvaLinha");
        t.start();
        try {
            synchronized (qual) { while (qual[0] == 0) qual.wait(); }
            android.os.Process.setThreadPriority(qual[0], android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY);
            String nome = new String(Files.readAllBytes(new File("/proc/self/task/" + qual[0] + "/comm").toPath())).trim();
            android.util.Log.i("ForjaProva", "prioridade " + android.os.Process.getThreadPriority(qual[0]) + " em " + nome);
        } catch (Exception e) { android.util.Log.i("ForjaProva", "prioridade: " + e); }
    }
    private final Runnable passo = new Runnable() {
        @Override public void run() {
            if (onde != null && !parado) { pinta(onde.getSurface(), quadros++, toque); if (quadros % 30 == 0) android.util.Log.i("ForjaProva", "quadro " + quadros); diz.setText(texto + "\nquadro " + quadros); }
            relogio.postDelayed(this, 33);
        }
    };
    @Override public void surfaceCreated(SurfaceHolder h) { onde = h; }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int a) { }
    @Override public void surfaceDestroyed(SurfaceHolder h) { onde = null; }
    @Override public void pausa() { parado = true; }
    @Override public void volta() { parado = false; }
    @Override public void fecha() { relogio.removeCallbacksAndMessages(null); onde = null; }
}
