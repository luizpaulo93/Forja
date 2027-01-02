// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.retro;

import android.system.ErrnoException;
import android.system.Os;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import app.forja.core.Pastas;
import app.forja.core.celular.Recado;
import app.forja.tela.Mais;
import app.forja.tela.N64;
import app.forja.tela.Opcoes;

/** O Nintendo 64: o núcleo do Joey64 */
public final class JogoN64 extends JogoRetro {
    /** Os botões do núcleo com alt-map: cada C tem o seu */
    static final int A = Toque.B, B = Toque.Y, Z = 12, L = Toque.SELECT, R = 13, C_CIMA = Toque.X, C_BAIXO = Toque.A, C_ESQ = Toque.L, C_DIR = Toque.R;
    private String pak;

    @Override Mais m() { return N64.MAIS; }
    @Override String processo() { return "n64"; }
    @Override Toque.Desenho desenho() { return Toque.N64; }
    @Override String[] nucleo() { return new String[] {"joey64", N64.NUCLEO}; }
    @Override boolean aoVivo(String o) { return o.contains("-pak"); }
    @Override String ajudaTrapacas() { return "Vale GameShark (8133B176 0008), com os pedaços separados por +."; }
    @Override String separaTrapacas() { return "$^"; }   // o núcleo recebe o código inteiro
    @Override void abriu() { toque.bastao((x, y) -> { tx = x; ty = y; manda(0); }); }

    @Override List<String> opcoes(File jogo, File pasta) {
        byte[] c = new byte[0x40];
        try (InputStream i = new FileInputStream(jogo)) { for (int n = 0, k; n < c.length && (k = i.read(c, n, c.length - n)) > 0; ) n += k; } catch (IOException e) { /* o núcleo dirá */ }
        if (pak == null) pak = pakDe(c);
        return N64.nucleo(this, chave, pak, texturas(c, pasta));
    }

    /** O banco do núcleo diz que jogos vibram e guardam o save no próprio cartucho (assets/forja/n64-vibra.txt): esses começam com o Rumble Pak, e os outros com o Controller Pak */
    private String pakDe(byte[] c) {
        String crc = String.format(Locale.ROOT, "%02X%02X%02X%02X%02X%02X%02X%02X", c[0x10], c[0x11], c[0x12], c[0x13], c[0x14], c[0x15], c[0x16], c[0x17]);
        try (BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open("forja/n64-vibra.txt"), StandardCharsets.US_ASCII))) { for (String l; (l = r.readLine()) != null; ) if (l.equals(crc)) return "rumble"; } catch (IOException e) { /* fica o padrão */ }
        return "memory";
    }

    /** O pacote de texturas da pasta do jogo aparece para o núcleo no lugar em que ele procura, pelo nome que está no cartucho */
    private boolean texturas(byte[] c, File pasta) {
        File de = new File(pasta, Pastas.TEXTURAS);
        String[] l = de.list();
        if (l == null || l.length == 0) return false;
        String nome = new String(c, 0x20, 20, StandardCharsets.ISO_8859_1).replaceAll("[\\p{Cntrl}:]", " ").trim();
        if (nome.isEmpty()) return false;
        File base = new File(getFilesDir(), "n64-sistema/Mupen64plus/hires_texture"), para = new File(base, nome);
        for (String x : l) if (x.equalsIgnoreCase(nome) && new File(de, x).isDirectory()) de = new File(de, x);   // o zip do pacote costuma trazer a pasta com o nome
        try {
            base.mkdirs();
            try { Os.remove(para.getPath()); } catch (ErrnoException e) { /* não havia */ }
            Os.symlink(de.getPath(), para.getPath());
            File cache = new File(getFilesDir(), "n64-sistema/Mupen64plus/cache");
            cache.mkdirs();
            for (String x : l) if (x.toLowerCase(Locale.ROOT).matches(".*\\.(hts|htc)")) { File d = new File(cache, x); try { Os.remove(d.getPath()); } catch (ErrnoException e) { /* idem */ } Os.symlink(new File(de, x).getPath(), d.getPath()); }
            return true;
        } catch (ErrnoException e) { Log.w("Forja", "texturas: " + e); return false; }
    }

    /** Automático: quando o jogo não chega à velocidade dele por seis segundos, a resolução desce um degrau e o jogo reabre no mesmo ponto */
    @Override void mede(float ms, float quadro, float fps) {
        boolean fraco = dev.peanuts.app.Aparelho.fraco(this);   // num aparelho simples, reage mais cedo
        if (segundos < (fraco ? 10 : 15)) return;              // no começo o núcleo ainda prepara os desenhos
        lentos = fps * quadro < 930 ? lentos + 1 : 0;
        if (lentos < (fraco ? 4 : 6)) return;
        lentos = 0;
        int i = Arrays.asList(N64.DEGRAUS).indexOf(valor(N64.RESOLUCAO));
        if (i <= 0) return;
        Opcoes p = N64.opcoes(this);
        p.escreve(chave, "medido", N64.DEGRAUS[i - 1]);
        Log.i("Forja", "n64 automático: de " + N64.DEGRAUS[i] + " para " + N64.DEGRAUS[i - 1] + " linhas (" + fps + " quadros/s)");
        avisa("Ajustando a imagem para o jogo rodar liso");
        reabre();
    }

    // ---- Controles: o analógico é de verdade, e os C ficam no analógico direito ----

    private float tx, ty;
    private final float[][] ex = new float[5][2], fx = new float[5][2];   // o do controle e o do celular

    @Override int analogico(int j, MotionEvent e) {
        float x = e.getAxisValue(MotionEvent.AXIS_X), y = e.getAxisValue(MotionEvent.AXIS_Y), folga = num("folga") / 100f, q = (float) Math.hypot(x, y);
        if (q <= folga) x = y = 0; else { float k = Math.min(1, (q - folga) / (1 - folga)) / q; x *= k; y *= k; }
        ex[j][0] = x; ex[j][1] = y;
        manda(j);
        float cx = e.getAxisValue(MotionEvent.AXIS_Z), cy = e.getAxisValue(MotionEvent.AXIS_RZ);
        float gz = Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE));
        return hat(e.getAxisValue(MotionEvent.AXIS_HAT_X), e.getAxisValue(MotionEvent.AXIS_HAT_Y))
                | (cx < -.5f ? 1 << C_ESQ : cx > .5f ? 1 << C_DIR : 0) | (cy < -.5f ? 1 << C_CIMA : cy > .5f ? 1 << C_BAIXO : 0) | (gz > .4f ? 1 << Z : 0);
    }
    private void manda(int j) {
        float x = ex[j][0] + fx[j][0] + (j == 0 ? tx : 0), y = ex[j][1] + fx[j][1] + (j == 0 ? ty : 0), k = num("curso") / 100f;
        Motor.eixos(j, eixo(x * k), eixo(y * k), 0, 0);
    }
    private static int eixo(float v) { return Math.round(Math.max(-1, Math.min(1, v)) * 32767); }

    private static final int[][] CELULAR = {{Recado.A, A}, {Recado.B, B}, {Recado.ZL, Z}, {Recado.C, L}, {Recado.Z, R}, {Recado.MAIS, Toque.START}, {Recado.UM, C_CIMA}, {Recado.DOIS, C_BAIXO}, {Recado.CLIQUE, C_ESQ}, {Recado.CLIQUE2, C_DIR},
            {Recado.CIMA, Toque.CIMA}, {Recado.BAIXO, Toque.BAIXO}, {Recado.ESQUERDA, Toque.ESQ}, {Recado.DIREITA, Toque.DIR}};
    @Override int[][] botoesDoCelular() { return CELULAR; }
    @Override int desenhoDoCelular() { return Recado.N64; }
    /** Os eixos do núcleo crescem para baixo */
    @Override void alavancaDoCelular(int j, float x, float y) { fx[j][0] = x; fx[j][1] = -y; manda(j); }

    @Override int botao(int tecla) {
        switch (tecla) {
            case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_X: return A;
            case KeyEvent.KEYCODE_BUTTON_X: case KeyEvent.KEYCODE_Z: return B;
            case KeyEvent.KEYCODE_BUTTON_B: return C_BAIXO;
            case KeyEvent.KEYCODE_BUTTON_Y: return C_ESQ;
            case KeyEvent.KEYCODE_BUTTON_L2: case KeyEvent.KEYCODE_BUTTON_L1: case KeyEvent.KEYCODE_SPACE: return Z;
            case KeyEvent.KEYCODE_BUTTON_SELECT: case KeyEvent.KEYCODE_Q: return L;
            case KeyEvent.KEYCODE_BUTTON_R1: case KeyEvent.KEYCODE_BUTTON_R2: case KeyEvent.KEYCODE_W: return R;
            case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_ENTER: return Toque.START;
            case KeyEvent.KEYCODE_DPAD_UP: return Toque.CIMA;
            case KeyEvent.KEYCODE_DPAD_DOWN: return Toque.BAIXO;
            case KeyEvent.KEYCODE_DPAD_LEFT: return Toque.ESQ;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return Toque.DIR;
            case KeyEvent.KEYCODE_I: return C_CIMA;
            case KeyEvent.KEYCODE_K: return C_BAIXO;
            case KeyEvent.KEYCODE_J: return C_ESQ;
            case KeyEvent.KEYCODE_L: return C_DIR;
            default: return -1;
        }
    }
}
