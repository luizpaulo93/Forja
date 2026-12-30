// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.retro;

import android.system.ErrnoException;
import android.system.Os;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import app.forja.core.Pastas;
import app.forja.tela.Mais;
import app.forja.tela.Opcoes;
import app.forja.tela.Psp;

/** O PSP: o PPSSPP */
public final class JogoPsp extends JogoRetro {
    @Override Mais m() { return Psp.MAIS; }
    @Override String processo() { return "psp"; }
    @Override Toque.Desenho desenho() { return Toque.PSP; }
    @Override String[] nucleo() { return new String[] {"ppsspp", Psp.NUCLEO}; }
    @Override List<String> opcoes(File jogo, File pasta) { return Psp.nucleo(this, chave, texturas(pasta) != null); }
    /** Tudo o que não precisa reabrir muda na hora */
    @Override boolean aoVivo(String o) { return !o.matches("ppsspp_(backend|cpu_core|fast_memory|texture_replacement|io_timing_method|psp_model|button_preference|language|memstick_inserted|enable_wlan|detect_vsync_swap_interval|inflight_frames)"); }
    @Override int intervalo() { return 120; }
    @Override boolean grande() { return true; }
    @Override void herda(String jogo) { }
    @Override void abriu() { toque.bastao((x, y) -> { tx = x; ty = y; manda(0); }); }

    // ---- O que o motor lê: os arquivos dele, e a pasta do jogo ----

    @Override void prepara(File sistema, File pasta) throws IOException {
        dados(new File(sistema, "PPSSPP"));
        saves(new File(pasta, Pastas.SAVES));
        try {
            if (chave.matches("[A-Z]{4}\\d{5}")) { Os.setenv("FORJA_JOGO", chave, true); Os.setenv("FORJA_DLC", new File(pasta, Pastas.DLC).getPath(), true); }
            File t = texturas(pasta);
            if (t != null) Os.setenv("FORJA_TEXTURAS", t.getPath(), true);
        } catch (ErrnoException e) { throw new IOException(e); }
    }

    /** Um save copiado do cartão do PSP, com a pasta dele ou dentro de SAVEDATA, solto em Saves: vai para onde o jogo o lê */
    private static void saves(File d) {
        File alvo = Psp.saves(d);
        for (File de : new File[] {d, new File(d, "SAVEDATA")}) {
            File[] l = de.listFiles(f -> f.isDirectory() && new File(f, "PARAM.SFO").isFile());
            if (l != null) for (File f : l) { File x = new File(alvo, f.getName()); if (!x.exists() && (alvo.isDirectory() || alvo.mkdirs()) && !f.renameTo(x)) Log.w("Forja", "save: não movi " + f.getName()); }
        }
    }

    /** As fontes, os consertos de cada jogo e os textos do PPSSPP saem do app uma vez por versão */
    private void dados(File d) throws IOException {
        File v = new File(d, "forja-versao.txt");
        String agora;
        try { agora = String.valueOf(getPackageManager().getPackageInfo(getPackageName(), 0).lastUpdateTime); } catch (android.content.pm.PackageManager.NameNotFoundException e) { agora = Psp.VERSAO; }
        if (v.isFile() && new String(Files.readAllBytes(v.toPath()), StandardCharsets.UTF_8).equals(agora)) return;
        String raiz = d.getParentFile().getCanonicalPath() + File.separator;
        byte[] b = new byte[1 << 16];
        try (ZipInputStream z = new ZipInputStream(getAssets().open("psp-dados.zip"))) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                File f = new File(d.getParentFile(), e.getName());
                if (e.isDirectory() || !f.getCanonicalPath().startsWith(raiz)) continue;
                File p = f.getParentFile();
                if (!p.isDirectory() && !p.mkdirs()) throw new IOException("não consegui criar " + p);
                try (OutputStream o = new FileOutputStream(f)) { for (int n; (n = z.read(b)) > 0; ) o.write(b, 0, n); }
            }
        }
        Files.write(v.toPath(), agora.getBytes(StandardCharsets.UTF_8));
    }

    /** A pasta do pacote de texturas: a que tem o textures.ini, senão a primeira com imagens. Um pacote costuma vir com uma ou duas pastas em volta. null: não há pacote */
    private static File texturas(File pasta) {
        ArrayDeque<File> l = new ArrayDeque<>();
        l.add(new File(pasta, Pastas.TEXTURAS));
        File comImagem = null;
        for (int n = 0; !l.isEmpty() && n < 400; n++) {
            File[] x = l.poll().listFiles();
            if (x == null) continue;
            Arrays.sort(x);
            for (File f : x) {
                String s = f.getName().toLowerCase(Locale.ROOT);
                if (f.isDirectory()) l.add(f);
                else if (s.equals("textures.ini") || s.equals("textures.zip")) return f.getParentFile();
                else if (comImagem == null && s.matches(".*\\.(png|dds|ktx2|zim|basis)")) comImagem = f.getParentFile();
            }
        }
        return comImagem;
    }

    /** O save mais novo: o de uma pasta é o mais novo dos arquivos dela */
    @Override long quandoSave(String jogo) {
        long t = 0;
        File[] l = Psp.saves(estados.arquivo("x").getParentFile().getParentFile()).listFiles(File::isDirectory);
        if (l != null) for (File d : l) { File[] x = d.listFiles(File::isFile); if (x != null) for (File f : x) t = Math.max(t, f.lastModified()); }
        return t;
    }

    // ---- Trapaças: o motor só as aceita com o jogo ligado ----

    private boolean ligado;
    @Override void apareceu() { ligado = true; trapacas(); }
    @Override void trapacas() { if (ligado) super.trapacas(); }
    @Override String ajudaTrapacas() { return "Vale CWCheat (0x2012ABCD 0x00000063). Os pedaços do mesmo código vão separados por +."; }
    @Override String separaTrapacas() { return "$^"; }
    @Override String codigo(String c) { return c.replace("_L", " ").replace("0X", "0x").trim().replaceAll("[+\\s]+", "+"); }

    /** Automático: quando o jogo não chega à velocidade dele por seis segundos, a resolução desce um degrau, com o jogo andando */
    @Override void mede(float ms, float quadro, float fps) {
        if (segundos < 20) return;                             // no começo o motor ainda traduz o jogo e prepara os desenhos
        lentos = fps * quadro < 930 ? lentos + 1 : 0;
        if (lentos < 6) return;
        lentos = 0;
        int i = Arrays.asList(Psp.DEGRAUS).indexOf(valor(Psp.RESOLUCAO));
        if (i <= 1) return;                                    // daqui para baixo quem segura é o processador, e a imagem não ajuda
        Opcoes p = Psp.opcoes(this);
        p.escreve(chave, "medido", Psp.DEGRAUS[i - 1]);
        Log.i("Forja", "psp automático: de " + Psp.DEGRAUS[i] + " para " + Psp.DEGRAUS[i - 1] + " vezes (" + fps + " quadros/s)");
        aplica();
    }

    // ---- Controles ----

    private float tx, ty;
    private final float[] ex = new float[2];

    @Override int analogico(int j, MotionEvent e) {
        float x = e.getAxisValue(MotionEvent.AXIS_X), y = e.getAxisValue(MotionEvent.AXIS_Y), folga = num("folga") / 100f, q = (float) Math.hypot(x, y);
        if (q <= folga) x = y = 0; else { float k = Math.min(1, (q - folga) / (1 - folga)) / q; x *= k; y *= k; }
        ex[0] = x; ex[1] = y;                                  // o PSP é de uma pessoa só: qualquer controle é o dela
        manda(j);
        int b = hat(e.getAxisValue(MotionEvent.AXIS_HAT_X), e.getAxisValue(MotionEvent.AXIS_HAT_Y));
        if (Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE)) > .4f) b |= 1 << Toque.L;
        if (Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS)) > .4f) b |= 1 << Toque.R;
        float cx = e.getAxisValue(MotionEvent.AXIS_Z), cy = e.getAxisValue(MotionEvent.AXIS_RZ);
        switch (num("direito")) {
            case 1: return b | (cx < -.5f ? 1 << Toque.Y : cx > .5f ? 1 << Toque.A : 0) | (cy < -.5f ? 1 << Toque.X : cy > .5f ? 1 << Toque.B : 0);
            case 2: return b | hat(cx, cy);
            case 3: return b | (cx < -.5f ? 1 << Toque.L : cx > .5f ? 1 << Toque.R : 0);
            default: return b;
        }
    }
    private void manda(int j) {
        float k = num("curso") / 100f;
        Motor.eixos(0, eixo((ex[0] + tx) * k), eixo((ex[1] + ty) * k), 0, 0);
    }
    @Override void larga() { ex[0] = ex[1] = tx = ty = 0; super.larga(); }
    private static int eixo(float v) { return Math.round(Math.max(-1, Math.min(1, v)) * 32767); }

    @Override int botao(int tecla) {
        switch (tecla) {
            case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_X: return Toque.B;
            case KeyEvent.KEYCODE_BUTTON_B: case KeyEvent.KEYCODE_C: return Toque.A;
            case KeyEvent.KEYCODE_BUTTON_X: case KeyEvent.KEYCODE_Z: return Toque.Y;
            case KeyEvent.KEYCODE_BUTTON_Y: case KeyEvent.KEYCODE_S: return Toque.X;
            case KeyEvent.KEYCODE_BUTTON_L1: case KeyEvent.KEYCODE_BUTTON_L2: case KeyEvent.KEYCODE_Q: return Toque.L;
            case KeyEvent.KEYCODE_BUTTON_R1: case KeyEvent.KEYCODE_BUTTON_R2: case KeyEvent.KEYCODE_W: return Toque.R;
            case KeyEvent.KEYCODE_BUTTON_SELECT: case KeyEvent.KEYCODE_SHIFT_RIGHT: return Toque.SELECT;
            case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_ENTER: return Toque.START;
            case KeyEvent.KEYCODE_DPAD_UP: return Toque.CIMA;
            case KeyEvent.KEYCODE_DPAD_DOWN: return Toque.BAIXO;
            case KeyEvent.KEYCODE_DPAD_LEFT: return Toque.ESQ;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return Toque.DIR;
            default: return -1;
        }
    }
}
