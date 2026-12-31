// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.util.Log;

import java.io.File;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import app.forja.core.Pastas;
import dev.peanuts.ui.ForjaSwitch;

/**
 * As pastas de jogos mudam com o app aberto: um jogo copiado pelo gerenciador de arquivos ou pelo cabo aparece sozinho, e o que saiu da pasta sai da lista.
 * Ao voltar para a biblioteca, e de tempos em tempos enquanto ela está na tela, olha só os nomes, os tamanhos e as datas; os jogos são lidos de novo quando algo
 * mudou e parou de mudar (uma cópia pela metade espera). Com um jogo na tela, nada é lido.
 */
public final class Vigia {
    private Vigia() {}

    public static final int PS2 = 0, MAIS = 1, SWITCH = 2, /** Forja/Jogos inteira, sem lista própria */ TUDO = 3;
    static Activity tela() { return tela; }
    private static final int TETO = 6000;   // arquivos por grupo: além disso, a conta para
    private static final long LOGO = 3_000, DEPOIS = 12_000, ASSENTA = 5_000;
    private static final String[] feita = new String[3];
    private static Activity tela;
    private static final ExecutorService FILA = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "forja-vigia"); t.setPriority(Thread.MIN_PRIORITY); return t; });
    private static final Runnable PASSO = Vigia::passo;

    /** A biblioteca veio para a frente (MainActivity.onResume) */
    static void comeca(Activity a) { tela = a; Forja.TELA.removeCallbacks(PASSO); Forja.TELA.postDelayed(PASSO, 250); }
    /** E saiu dela (MainActivity.onPause) */
    public static void para(Activity a) { if (tela == a) { tela = null; Forja.TELA.removeCallbacks(PASSO); } }

    /** Como o grupo estava quando a lista dele começou a ser lida */
    public static synchronized void leu(int g, String marca) { feita[g] = marca; }
    private static synchronized String antes(int g) { return feita[g]; }

    private static void passo() {
        Activity a = tela;
        if (a == null || a.isFinishing() || a.isDestroyed() || !Forja.acesso()) return;
        FILA.execute(() -> {
            boolean copiando = false;
            try {
                if (!jogando(a)) for (int g = PS2; g <= SWITCH; g++) {
                    String era = antes(g);
                    if (era == null) continue;   // a primeira leitura ainda não veio
                    long[] ultima = new long[1];
                    if (olha(a, g, ultima).equals(era)) continue;
                    if (Math.abs(System.currentTimeMillis() - ultima[0]) < ASSENTA) { copiando = true; continue; }
                    Log.i(Forja.TAG, "a pasta de jogos mudou: " + (g == PS2 ? "PS2" : g == MAIS ? "SNES, N64, Wii U, GameCube e Wii" : "Switch"));
                    if (g == PS2) JogosPs2.varre(a, true); else if (g == MAIS) JogosMais.varre(a, true); else Forja.TELA.post(() -> ForjaSwitch.releQuieto(a));
                }
            } catch (RuntimeException e) { Log.w(Forja.TAG, "vigia: " + e); }
            boolean c = copiando;
            Forja.TELA.post(() -> { if (tela == a) { Forja.TELA.removeCallbacks(PASSO); Forja.TELA.postDelayed(PASSO, c ? LOGO : DEPOIS); } });
        });
    }

    /** Um jogo está na tela (em janela dividida, por exemplo); um jogo parado no fundo não conta */
    static boolean jogando(Context c) {
        List<ActivityManager.RunningAppProcessInfo> l = c.getSystemService(ActivityManager.class).getRunningAppProcesses();
        if (l != null) for (ActivityManager.RunningAppProcessInfo p : l)
            if (p.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND && p.processName.matches(".*:(ps2|snes|n64|wiiu|dolphin|game)")) return true;
        return false;
    }

    /** O processo de um jogo está vivo, na tela ou não */
    static boolean aberto(Context c) {
        List<ActivityManager.RunningAppProcessInfo> l = c.getSystemService(ActivityManager.class).getRunningAppProcesses();
        if (l != null) for (ActivityManager.RunningAppProcessInfo p : l) if (p.processName.matches(".*:(ps2|snes|n64|wiiu|dolphin|game)")) return true;
        return false;
    }

    // ---- O que há nas pastas ----

    public static String marca(Context c, int g) { return olha(c, g, new long[1]); }

    private static String olha(Context c, int g, long[] ultima) {
        Conta x = new Conta(g);
        if (g == PS2) for (File p : app.forja.core.Mistura.juntas(PastasDeJogos.proprias(c, Pastas.Console.PS2), PastasDeJogos.mistas(c, Pastas.Console.PS2))) x.anda(p, 0);
        else if (g == MAIS) { List<File> l = PastasDeJogos.mistas(c, Pastas.Console.WII); for (Pastas.Console k : JogosMais.CONSOLES) l = app.forja.core.Mistura.juntas(l, PastasDeJogos.proprias(c, k)); for (File p : l) x.anda(p, 0); }
        else if (g == TUDO) for (Pastas p : PastasDeJogos.lugares()) x.anda(p.tudo(), 0);
        else for (File p : ForjaSwitch.raizes(c)) x.anda(p, 0);
        ultima[0] = x.ultima;
        return x.n + "|" + x.soma;
    }

    private static final class Conta {
        final int g; int n; long soma, ultima;
        Conta(int g) { this.g = g; }

        void anda(File d, int fundo) {
            File[] l = d.listFiles();
            if (l == null) return;
            boolean extraido = g != SWITCH && new File(d, "code").isDirectory() && new File(d, "meta").isDirectory();   // um jogo de Wii U em pasta: milhares de arquivos, o meta.xml basta
            for (File f : l) {
                if (n >= TETO) return;
                String nome = f.getName().toLowerCase(Locale.ROOT);
                if (nome.startsWith(".")) continue;
                if (f.isDirectory()) {
                    if (extraido) { if (nome.equals("meta")) poe(new File(f, "meta.xml")); else data(f.lastModified()); continue; }
                    if (g != SWITCH && app.forja.core.Mistura.dona(f).contains(Pastas.Console.SWITCH)) { n++; soma += f.getPath().hashCode() * 31L; data(f.lastModified()); continue; }   // um mod ou uma cópia de Switch, com milhares de arquivos
                    if (fundo < 5 && !(g == SWITCH && pula(nome))) anda(f, fundo + 1);
                } else if (g != SWITCH || nome.matches(".*\\.(nsp|nsz|xci|xcz|nup)") || nome.equals("main")) poe(f);
            }
        }
        /** Do Switch, o que o próprio app escreve ou o que não diz que jogo é */
        private static boolean pula(String n) { return n.equals("romfs") || n.equals("saves") || n.equals("logs") || n.equals("mods") || n.endsWith("-work"); }
        private void poe(File f) {
            long t = f.lastModified();
            n++;
            soma += (f.getPath().hashCode() * 31L + f.length()) * 1_000_003L + t;   // a ordem dos arquivos não importa
            data(t);
        }
        private void data(long t) { if (t > ultima && t < System.currentTimeMillis() + 60_000) ultima = t; }
    }
}
