// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.List;

import app.forja.core.Contrato;
import app.forja.core.Pastas;
import app.forja.core.Patch;
import app.forja.core.Sistema;
import app.forja.core.SyncPs2;
import dev.peanuts.app.R;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;
import dev.peanuts.ui.Toasts;

/** Starting a PS2 game or one of the core's pages, and what goes on around it: the game's folder goes in before, and the saves come back after */
final class Partida {
    private Partida() {}

    // ---- The disc a game plays: the original, or a translated or dubbed one from its folder ----

    static String versao(Context c, JogosPs2.Jogo j) { return Forja.prefs(c).getString("ps2_versao_" + j.chave(), null); }
    static void versao(Context c, JogosPs2.Jogo j, String caminho) { Forja.prefs(c).edit().putString("ps2_versao_" + j.chave(), caminho).apply(); }

    static SyncPs2.Versao escolhida(Context c, JogosPs2.Jogo j) {
        String v = versao(c, j); File d = j.pasta();
        if (v != null && d != null) for (SyncPs2.Versao x : SyncPs2.versoes(d)) if (x.arquivo.getPath().equals(v) || SyncPs2.pronto(new File(v)).equals(x.arquivo)) return x;
        return null;
    }

    static volatile boolean abrindo;

    static void joga(Activity a, JogosPs2.Jogo j) { joga(a, j, true); }

    /** retoma: no ponto exato em que parou, quando há um; senão, o jogo abre do começo, com os saves dele */
    static void joga(Activity a, JogosPs2.Jogo j, boolean retoma) {
        if (Cartao.falta(a)) return;
        if (Forja.sistema == null) { Toasts.makeText(a, "Conferindo a pasta Sistema, tente de novo em um instante", Toast.LENGTH_SHORT).show(); return; }
        Sistema.Bios bios = Forja.bios(a);
        if (bios == null) {
            new Sheet(a).setTitle("Falta a BIOS do PS2").setMessage("O jogo só abre com a BIOS do seu PlayStation 2. Coloque o arquivo .bin em Forja/Sistema, e o app confere sozinho.")
                    .setPositiveButton("Ver o que falta", (d, w) -> a.startActivity(new Intent(a, PaginaSistema.class))).setNegativeButton("Agora não", null).show();
            return;
        }
        abrindo = true;   // até o processo do PS2 existir, nenhum save entra por fora
        Forja.TELA.postDelayed(() -> abrindo = false, 20_000);
        Espera e = new Espera(a, j.nome);
        Context c = a.getApplicationContext();
        SyncPs2.Versao v = escolhida(a, j);
        Forja.FUNDO.execute(() -> {
            String aviso = null;
            File disco = j.arquivo, pasta = j.pasta();
            try {
                Atualizar.arruma(Pastas.Console.PS2, pasta);
                if (pasta != null && !Forja.ps2Aberto(c)) {
                    e.diz("Levando os saves da pasta do jogo…");
                    synchronized (SavesForja.PS2) { SyncPs2.entrar(pasta, Forja.PASTAS.dadosPs2(), j.serial); }
                }
                if (pasta != null) {
                    int n = SyncPs2.texturas(pasta, Forja.PASTAS.dadosPs2(), j.serial, (i, nome) -> { if (i % 25 == 0) e.diz("Instalando texturas: " + i); });
                    if (n > 0) texturasLigadas(c, j);
                }
                if (v != null) disco = v.patch ? aplica(j, v.arquivo, e) : v.arquivo;
            } catch (Patch.Parou x) {
                Forja.TELA.post(e::fecha);
                return;
            } catch (IOException | RuntimeException x) {
                Log.w(Forja.TAG, j.chave() + ": " + x);
                aviso = String.valueOf(x.getMessage());
                if (v != null && v.patch && !SyncPs2.pronto(v.arquivo).isFile()) {   // without its disc the version cannot play: say so and do not start another
                    String m = aviso;
                    Forja.TELA.post(() -> { e.fecha(); if (!a.isFinishing()) new Sheet(a).setTitle("Não deu para aplicar").setMessage(v.nome + "\n\n" + m).setPositiveButton("OK", null).show(); });
                    return;
                }
            }
            File d = disco; String m = aviso;
            Forja.TELA.post(() -> {
                e.fecha();
                if (a.isFinishing()) return;
                if (m != null) Toasts.makeText(a, "Parte da pasta do jogo não entrou: " + m, Toast.LENGTH_LONG).show();
                JogosPs2.jogou(a, j);
                if (j.serial != null) Forja.prefs(a).edit().putString("ps2_aberto", j.serial).commit();
                Intent i = intencao(a, j, bios);
                if (!Forja.ps2Aberto(a)) i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK);   // se o Android fechou o processo no fundo, o jogo de antes não volta no lugar deste
                a.startActivity(i.putExtra(Contrato.JOGO, d.getPath()).putExtra(Contrato.RETOMAR, retoma && ponto(a, j) != null));
            });
        });
    }

    // ---- De onde parou ----

    static boolean retomar(Context c) { return Forja.prefs(c).getBoolean("ps2_retomar", true); }
    static void retomar(Context c, boolean v) { Forja.prefs(c).edit().putBoolean("ps2_retomar", v).apply(); }

    /** O ponto exato em que este jogo parou, ou null */
    static File ponto(Context c, JogosPs2.Jogo j) {
        if (j.serial == null || !retomar(c)) return null;
        String s = j.serial.toUpperCase(java.util.Locale.ROOT);
        return SyncPs2.ponto(Forja.PASTAS.dadosPs2(), s, Forja.prefs(c).getLong("ps2_ponto_nao_" + s, 0), Forja.prefs(c).getLong("ps2_ponto_sim_" + s, 0));
    }

    /** Este item é um ponto exato que o jogo não vai usar agora, porque há um save mais novo que ele */
    static boolean pontoDeFora(Context c, String item) {
        String[] q = item.split("/");
        if (q.length != 3 || !q[0].equals("ps2") || !q[2].endsWith(SyncPs2.PONTO)) return false;
        android.content.SharedPreferences p = Forja.prefs(c);
        return SyncPs2.ponto(Forja.PASTAS.dadosPs2(), q[1], p.getLong("ps2_ponto_nao_" + q[1], 0), p.getLong("ps2_ponto_sim_" + q[1], 0)) == null;
    }

    /** A pessoa voltou a um save da lista: um cartão antigo deixa o ponto de agora de fora, e um ponto antigo passa a valer */
    static void voltouA(Context c, String item) {
        String[] q = item.split("/");
        if (q.length != 3 || !q[0].equals("ps2")) return;
        android.content.SharedPreferences.Editor e = Forja.prefs(c).edit();
        if (q[2].equals("cartao")) e.putLong("ps2_ponto_nao_" + q[1], System.currentTimeMillis()).remove("ps2_ponto_sim_" + q[1]);
        else if (q[2].endsWith(SyncPs2.PONTO)) {
            File f = new File(Forja.PASTAS.dadosPs2(), "sstates/" + q[1] + " " + q[2].substring(7) + ".p2s");
            e.putLong("ps2_ponto_sim_" + q[1], f.lastModified()).remove("ps2_ponto_nao_" + q[1]);
        } else return;
        e.commit();
    }

    /** New textures: the core only loads replacements with the option on, which Ponte turns on for this game */
    private static void texturasLigadas(Context c, JogosPs2.Jogo j) { Forja.prefs(c).edit().putBoolean("ps2_texturas_" + j.chave(), true).commit(); }

    private static File aplica(JogosPs2.Jogo j, File patch, Espera e) throws IOException {
        File pronto = SyncPs2.pronto(patch);
        if (pronto.isFile()) return pronto;
        String x = j.formato();
        if (!x.equals("ISO") && !x.equals("BIN") && !x.equals("IMG") && !x.equals("MDF"))
            throw new IOException("O patch precisa do disco sem compressão (ISO), e este está em " + x + ". Converta para ISO e tente de novo.");
        if (patch.getParentFile().getUsableSpace() < j.tamanho + (256L << 20)) throw new IOException("Falta espaço: a versão com o patch ocupa mais " + Forja.tamanho(j.tamanho) + ".");
        Patch.aplicar(j.arquivo, patch, pronto, (f, t) -> { e.anda("Aplicando o patch", f, t); return !e.parou; });
        return pronto;
    }

    private static Intent intencao(Context c, JogosPs2.Jogo j, Sistema.Bios bios) {
        Intent i = new Intent().setClassName(c.getPackageName(), Contrato.ATIVIDADE_PS2).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(Contrato.RAIZ, Forja.PASTAS.console(Pastas.Console.PS2).getPath()).putExtra(Contrato.GUARDAR, retomar(c));
        if (bios != null) i.putExtra(Contrato.BIOS, bios.arquivo.getPath());
        if (j != null) {
            i.putExtra(Contrato.NOME, j.nome).putExtra(Contrato.SERIAL, j.serial).putExtra(Contrato.TEXTURAS, Forja.prefs(c).getBoolean("ps2_texturas_" + j.chave(), false));
            if (j.serial != null) i.putExtra(Contrato.QUALIDADE, QualidadePs2.pedido(c, j));
            File d = j.pasta();
            if (d != null) i.putExtra(Contrato.PASTA, d.getPath());
            File capa = JogosPs2.arquivoDaCapa(c, j);
            if (capa != null) i.putExtra(Contrato.CAPA, capa.getPath());
        }
        return i;
    }

    /** One of the core's own pages (Ponte.rotaDe), for a game or, with null, for all of them */
    static void pagina(Activity a, JogosPs2.Jogo j, String rota) {
        Intent i = intencao(a, j, Forja.bios(a)).putExtra(Contrato.ROTA, rota);
        if (j != null) i.putExtra(Contrato.JOGO, j.arquivo.getPath());
        if (Forja.ps2Aberto(a)) {
            new Sheet(a).setTitle("Há um jogo de PS2 aberto").setMessage("Para mudar ajustes com ele aberto, use o menu dentro do jogo. Se preferir, feche o jogo e volte aqui.").setPositiveButton("OK", null).show();
            return;
        }
        a.startActivity(i);
    }

    // ---- After ----

    private static int tentativas;

    /** A Forja screen is in front again: once the core's process is gone, what it saved goes to the game's folder */
    public static void voltou(Activity a) {
        String s = Forja.prefs(a).getString("ps2_aberto", null);
        if (s == null) return;
        tentativas = 0;
        guarda(a.getApplicationContext(), s);
    }

    private static void guarda(Context c, String serial) {
        if (Forja.ps2Aberto(c)) {   // it is still closing, or the player only switched windows: a minute of looking, then the next return
            if (tentativas++ < 30) Forja.TELA.postDelayed(() -> guarda(c, serial), 2000);
            return;
        }
        Forja.FUNDO.execute(() -> {
            File d = Forja.PASTAS.achar(Pastas.Console.PS2, serial);
            try {
                if (d != null) {
                    List<String> l = SyncPs2.sair(d, Forja.PASTAS.dadosPs2(), serial);
                    Log.i(Forja.TAG, serial + ": " + l.size() + " save(s) para a pasta do jogo");
                }
                if (serial.equals(Forja.prefs(c).getString("ps2_aberto", null))) Forja.prefs(c).edit().remove("ps2_aberto").commit();
                SavesForja.passa(c, true);
            } catch (IOException | RuntimeException e) {
                Log.w(Forja.TAG, serial + ": " + e);
                Forja.TELA.post(() -> Toasts.makeText(c, "Os saves ficaram no cartão do emulador, mas não foram copiados para a pasta do jogo: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
            Forja.mudou();
        });
    }

    /** What is being done before a game opens, shown only when it takes a moment, with a way out */
    static final class Espera {
        volatile boolean parou;
        private final TextView texto; private final ProgressBar barra; private final AlertDialog d; private boolean fechada;
        private long ultima;
        Espera(Activity a, String titulo) { this(a, titulo, true); }
        /** cancela: false para o que é rápido e não deve parar no meio */
        Espera(Activity a, String titulo, boolean cancela) {
            LinearLayout l = new LinearLayout(a);
            l.setOrientation(LinearLayout.VERTICAL);
            l.setGravity(Gravity.CENTER_HORIZONTAL);
            texto = PUi.body(a, "Preparando…");
            l.addView(texto, PUi.fill());
            barra = PUi.progress(a);
            barra.setIndeterminate(true);
            PUi.add(l, barra, 12);
            Sheet s = new Sheet(a).setTitle(titulo).setView(l).setCancelable(false);
            d = (cancela ? s.setNegativeButton("Cancelar", (x, w) -> parou = true) : s).create();
            Forja.TELA.postDelayed(() -> { if (!fechada && !a.isFinishing() && !a.isDestroyed()) d.show(); }, 350);
        }
        void diz(String s) { Forja.TELA.post(() -> texto.setText(s)); }
        void anda(String s, long feito, long total) {
            long t = System.currentTimeMillis();
            if (t - ultima < 200) return;
            ultima = t;
            Forja.TELA.post(() -> {
                texto.setText(total > 0 ? s + ": " + feito * 100 / total + "%" : s);
                if (total > 0) { barra.setIndeterminate(false); barra.setMax(1000); barra.setProgress((int) (feito * 1000 / total)); }
            });
        }
        void fecha() { fechada = true; if (d.isShowing()) try { d.dismiss(); } catch (RuntimeException e) { /* its window went first */ } }
    }
}
