// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.prova;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.io.File;
import java.nio.file.Files;

import app.forja.funcao.Emulador;

/** Uma função de mentira, para o teste do encaixe: uma cor feita por código nativo, um contador no lugar do save e dois jeitos de dar errado. Não é um emulador */
public class Prova implements Emulador, SurfaceHolder.Callback {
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
        for (File x : j.atualizacoes) android.util.Log.i("ForjaProva", "atualização " + sha(x));
        android.util.Log.i("ForjaProva", "base " + sha(j.base) + " de " + j.base.getPath());
        texto = "Prova de " + j.nome + "\n" + j.titulo + ", " + (j.base.length() >> 10) + " KB, " + j.atualizacoes.size() + " atualização\nchaves: " + (j.chaves != null && j.chaves.canRead() ? "sim" : "não") + ", firmware: " + (j.firmware != null && j.firmware.exists() ? "sim" : "não") + "\nvez " + (vezes + 1);
        android.util.Log.i("ForjaProva", texto.replace('\n', ';'));
        SurfaceView v = new SurfaceView(a);
        v.getHolder().addCallback(this);
        v.setOnTouchListener((x, e) -> { toque = e.getActionMasked() != MotionEvent.ACTION_UP; return true; });
        tela.addView(v, new FrameLayout.LayoutParams(-1, -1));
        diz = new TextView(a); diz.setTextSize(22); diz.setTextColor(0xFFFFFFFF); diz.setPadding(60, 60, 60, 60);
        tela.addView(diz);
        if (j.celular != null) {   // como o menu de uma função de verdade
            menu = new Button(a); menu.setAllCaps(false); menu.setText("Menu do jogo"); menu.setOnClickListener(v1 -> j.celular.abre());
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, android.view.Gravity.BOTTOM | android.view.Gravity.RIGHT); p.rightMargin = p.bottomMargin = 80; tela.addView(menu, p);
        }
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
            if (onde != null && !parado) { pinta(onde.getSurface(), quadros++, toque); if (quadros % 30 == 0) android.util.Log.i("ForjaProva", "quadro " + quadros); if (fones == 0 && quadros % 60 == 1) diz.setText(texto + "\nquadro " + quadros); }
            relogio.postDelayed(this, 33);
        }
    };
    @Override public void surfaceCreated(SurfaceHolder h) { onde = h; }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int a) { }
    @Override public void surfaceDestroyed(SurfaceHolder h) { onde = null; }
    @Override public void pausa() { parado = true; }
    @Override public void volta() { parado = false; }
    @Override public void fecha() { relogio.removeCallbacksAndMessages(null); onde = null; }

    // ---- Os celulares: o que chega vai para o registro, que o teste lê ----
    private volatile int fones;
    private Button menu;
    private final java.util.TreeMap<Integer, java.util.TreeSet<String>> aperta = new java.util.TreeMap<>();
    private final int[] medidas = new int[4]; private final float[] giro = new float[4];
    static void conta(String s) { android.util.Log.i("ForjaProva", s); }
    static String sha(File f) throws Exception {
        java.security.MessageDigest d = java.security.MessageDigest.getInstance("SHA-256"); byte[] b = new byte[1 << 20]; try (java.io.InputStream in = new java.io.FileInputStream(f)) { for (int n; (n = in.read(b)) > 0; ) d.update(b, 0, n); }
        StringBuilder s = new StringBuilder(); for (byte x : d.digest()) s.append(String.format("%02x", x)); return s + " " + f.length();
    }
    @Override public boolean comCelular() { return true; }
    @Override public void celulares(int pessoas, boolean movimento, boolean ajuda) { fones = pessoas; synchronized (aperta) { aperta.clear(); } conta("celulares " + pessoas + (movimento ? " mexe" : " botoes") + (ajuda ? " ajuda" : " outro")); }
    @Override public void celularLigado(boolean[] l) { conta("ligados " + java.util.Arrays.toString(l)); }
    @Override public void celularBotao(int j, int tecla, boolean s) {
        synchronized (aperta) { java.util.TreeSet<String> l = aperta.computeIfAbsent(j, k -> new java.util.TreeSet<>()); String t = android.view.KeyEvent.keyCodeToString(tecla).replaceAll("KEYCODE_(BUTTON_)?", ""); if (s) l.add(t); else l.remove(t); conta("apertados " + aperta); }
    }
    @Override public void celularDirecional(int j, int qual, float x, float y) { conta(String.format(java.util.Locale.ROOT, "direcional %d.%d %.1f %.1f", j, qual, x, y)); }
    @Override public void celularMovimento(int j, long nanos, float[] m) {
        giro[j] = Math.max(giro[j], Math.abs(m[4]));
        if (++medidas[j] % 400 == 0) { conta(String.format(java.util.Locale.ROOT, "movimento %d força %.1f %.1f %.1f giro %.1f", j, m[0], m[1], m[2], giro[j])); giro[j] = 0; }
    }
}
