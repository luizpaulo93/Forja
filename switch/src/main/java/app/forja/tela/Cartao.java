// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Environment;
import android.os.Process;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.util.Log;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

import app.forja.core.Juncao;
import app.forja.core.Lugar;
import app.forja.core.Mudanca;
import app.forja.core.Pastas;
import dev.peanuts.app.AppStorage;
import dev.peanuts.ui.ForjaSwitch;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;

/**
 * A pasta Forja na memória do aparelho ou no cartão SD. Trocar de lugar junta as duas pastas (Juncao), sem tirar nada da de antes, e recomeça o app já no lugar novo.
 * A troca é anotada antes do primeiro passo que muda o app: se ele fechar nesse momento, termina ao abrir.
 */
public final class Cartao {
    private Cartao() {}

    private static File diario(Context c) { return new File(c.getFilesDir(), "troca.tsv"); }

    /** No começo de cada processo (ForjaApp) */
    public static void abre(Context c, boolean principal) {
        if (principal && diario(c).isFile()) termina(c);
        Lugar.abre(c.getFilesDir(), Environment.getExternalStorageDirectory());
        if (principal) Lugar.outra(segunda(c));
    }

    /** A pasta Forja do lugar que não é o de agora, com jogos que também contam. A do cartão é achada sozinha; se a pessoa apontou outra, vale a dela */
    static File segunda(Context c) {
        File r = Lugar.raiz();
        if (noCartao(r)) return Lugar.doAparelho();
        String s = Forja.prefs(c).getString("outra", null);
        if (s != null && new File(s).isDirectory()) return new File(s);
        try { for (StorageVolume v : todos(c)) { File f = Lugar.acha(v.getDirectory()); if (Lugar.parece(f)) return f; } } catch (RuntimeException e) { Log.w(Forja.TAG, "cartão: " + e); }
        return null;
    }
    /** O cartão entrou ou saiu com o Forja no aparelho: os jogos dele aparecem ou somem da lista. true: mudou */
    static boolean olhaOutra(Context c) {
        File era = Lugar.outra(), e = segunda(c);
        if (java.util.Objects.equals(antes, e) && java.util.Objects.equals(era, e)) return false;
        antes = e; Lugar.outra(e);
        return !java.util.Objects.equals(era, e);
    }
    private static File antes;
    /** O cartão que o app pode usar agora; null: nenhum */
    static StorageVolume cartao(Context c) { List<StorageVolume> l = todos(c); return l.isEmpty() ? null : l.get(0); }

    // ---- Onde está ----

    /** Os cartões e pendrives que o Android lê agora */
    static List<StorageVolume> todos(Context c) {
        List<StorageVolume> l = new ArrayList<>();
        for (StorageVolume v : c.getSystemService(StorageManager.class).getStorageVolumes()) {
            File d = v.getDirectory();
            if (d != null && !v.isPrimary() && Environment.MEDIA_MOUNTED.equals(v.getState()) && Lugar.cartao(d) != null) l.add(v);
        }
        return l;
    }
    static boolean fora(Context c, File cartao) { return !montado(c, cartao); }
    private static boolean montado(Context c, File cartao) { for (StorageVolume v : todos(c)) if (cartao.equals(v.getDirectory())) return true; return false; }
    static boolean noCartao(File f) { return Lugar.cartao(f) != null; }
    static String nome(File f) { return noCartao(f) ? "cartão SD" : "memória do aparelho"; }
    /** O caminho como a pessoa o vê no gerenciador de arquivos */
    static String caminho(File f) {
        File r = noCartao(f) ? Lugar.cartao(f) : Environment.getExternalStorageDirectory();
        return RecebeSaves.primeira(nome(f)) + (f.equals(r) ? "" : ", pasta " + r.toPath().relativize(f.toPath()));
    }
    static String linha(Context c) {
        File r = Lugar.raiz();
        if (!Lugar.pronto()) return "No cartão SD, que não está no aparelho";
        return (noCartao(r) ? "No cartão SD" : "Na memória do aparelho") + ". Livres: " + Forja.tamanho(r.getUsableSpace()) + (noCartao(r) || todos(c).isEmpty() ? "" : ". Toque para passar tudo para o cartão SD");
    }

    // ---- O cartão sai e volta ----

    private static Boolean estava;
    private static boolean vigiando;
    static void vigia(Context c) {
        if (estava == null) estava = Lugar.pronto();
        if (vigiando) return;
        vigiando = true;
        IntentFilter f = new IntentFilter(Intent.ACTION_MEDIA_MOUNTED);
        for (String s : new String[] {Intent.ACTION_MEDIA_EJECT, Intent.ACTION_MEDIA_UNMOUNTED, Intent.ACTION_MEDIA_REMOVED, Intent.ACTION_MEDIA_BAD_REMOVAL}) f.addAction(s);
        f.addDataScheme("file");
        c.getApplicationContext().registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context x, Intent i) { Forja.TELA.postDelayed(() -> { Activity a = Vigia.tela(); if (a != null && !mudou(a) && Forja.acesso()) { if (olhaOutra(a)) { Forja.releJogos(a); Forja.mudou(); } Passagem.retoma(a); } }, 700); }
        }, f, Context.RECEIVER_EXPORTED);
    }
    /** O cartão saiu ou voltou desde que a tela foi montada: o app recomeça, para não ficar com nada do estado de antes. true: recomeçando */
    static boolean mudou(Activity a) {
        if (Passagem.agora != null) return false;   // quem copia diz o que houve
        if (estava == null || estava == Lugar.pronto()) return false;
        Log.i(Forja.TAG, "a pasta Forja " + (Lugar.pronto() ? "voltou" : "saiu do alcance"));
        recomeca(a);
        return true;
    }

    /** Antes de abrir um jogo. true: a pasta não está ao alcance, e a pessoa já sabe */
    static boolean falta(Activity a) {
        if (Passagem.agora != null) { dev.peanuts.ui.Toasts.makeText(a, "Espere a passagem dos jogos terminar", android.widget.Toast.LENGTH_LONG).show(); return true; }
        if (Lugar.pronto()) return false;
        dev.peanuts.ui.Toasts.makeText(a, "O cartão SD não está no aparelho", android.widget.Toast.LENGTH_LONG).show();
        return true;
    }

    /** A tela inicial enquanto a pasta escolhida não está ao alcance */
    static void fora(Activity a, LinearLayout content) {
        File r = Lugar.raiz(), k = Lugar.cartao(r);
        boolean cartao = k != null && !montado(a, k);
        LinearLayout c = PUi.card(a);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView i = new ImageView(a);
        i.setImageDrawable(Tela.icone(a, "storage"));
        c.addView(i, new LinearLayout.LayoutParams(PUi.dp(a, 56), PUi.dp(a, 56)));
        TextView t = PUi.heading(a, cartao ? "O cartão SD não está no aparelho" : "Não achei a pasta do Forja");
        t.setGravity(Gravity.CENTER);
        PUi.add(c, t, 12);
        TextView s = PUi.body(a, cartao ? "O Forja estava nele. Para jogar sem o cartão, use a memória interna: o app volta para a pasta Forja do aparelho, e o que está no cartão fica como está. Quando ele voltar, os jogos e os saves mais novos dele aparecem sozinhos."
                : "Ela estava em: " + caminho(r) + ". Se você mudou o nome dela ou o lugar, mostre onde está agora. Nada foi criado nem apagado.");
        s.setGravity(Gravity.CENTER);
        PUi.add(c, s, 8);
        if (cartao) PUi.add(c, PUi.button(a, "Usar a memória interna", PUi.Kind.PRIMARY, v -> usa(a, Lugar.doAparelho())), 18);
        PUi.add(c, PUi.button(a, "Procurar de novo", cartao ? PUi.Kind.TONAL : PUi.Kind.PRIMARY, v -> { if (!mudou(a)) dev.peanuts.ui.Toasts.makeText(a, cartao ? "O cartão ainda não apareceu" : "A pasta ainda não está lá", android.widget.Toast.LENGTH_SHORT).show(); }), cartao ? 8 : 18);
        PUi.add(c, PUi.button(a, "Escolher outro lugar", PUi.Kind.QUIET, v -> a.startActivity(new Intent(a, PaginaLugar.class))), 6);
        PUi.add(content, c, 16);
    }

    // ---- Trocar ----

    /** Vê os dois lados, mostra o que vai acontecer e só muda depois do toque */
    static void troca(Activity a, File apontada) { troca(a, apontada, true); }
    /** jogos: false leva só Sistema, Saves e os dados do app; os jogos ficam, e o app os lê de lá */
    static void troca(Activity a, File apontada, boolean jogos) { troca(a, apontada, jogos, false); }
    /** retoma: uma que parou no meio; a pessoa já disse sim, e a cópia segue sem perguntar de novo */
    static void troca(Activity a, File apontada, boolean jogos, boolean retoma) {
        if (Passagem.agora != null) return;
        File de = Lugar.raiz(), para = retoma ? apontada : Lugar.acha(apontada);
        // com jogos nos dois lugares, cada console fica onde está até a pessoa mudar
        String nao = para.equals(de) && Lugar.pronto() ? "O Forja já está nesta pasta." : para.toPath().startsWith(de.toPath()) || de.toPath().startsWith(para.toPath()) && !para.equals(de) ? "Esta pasta está dentro da que o Forja usa agora, ou em volta dela. Escolha outra."
                : ForjaSwitch.montando() ? "Espere a montagem do jogo de Switch terminar e tente de novo." : Vigia.aberto(a) ? "Feche o jogo que está aberto e tente de novo. Se não houver nenhum na tela, procure nos apps recentes." : null;
        if (retoma && para.equals(de)) { Passagem.limpa(a); Forja.mudou(); return; }   // terminou logo antes de parar
        if (nao != null) { new Sheet(a).setTitle("Ainda não").setMessage(nao).setPositiveButton("OK", null).show(); return; }
        if (!Lugar.pronto()) { semOutro(a, para); return; }
        Partida.Espera e = new Partida.Espera(a, "Vendo os dois lugares");
        Context c = a.getApplicationContext();
        SavesForja.depois(() -> {
            Juncao j = null; String erro = null;
            boolean nova = !para.isDirectory();
            try {
                e.diz("Guardando os saves de agora…");
                if (!dev.peanuts.PeanutsPrefs.soLeitura(de)) SavesForja.guardaTudo(c);   // de um cartão que não aceita gravações, os saves dos jogos vão do jeito que estão
                e.diz("Comparando as duas pastas…");
                List<Collection<File>> saves = new ArrayList<>();
                for (SavesForja.Local l : SavesForja.locais(c)) saves.add(new ArrayList<>(l.arquivos().values()));
                j = Juncao.plano(de, para, saves, () -> !e.parou);
                File x = AppStorage.root(c, de), y = AppStorage.root(c, para);
                if (!x.equals(y)) for (String n : AppStorage.MOVES) if (new File(x, n).isDirectory()) j.mais(new File(x, n), new File(y, n), saves);
            } catch (IOException | InterruptedException | RuntimeException x) { Log.w(Forja.TAG, "troca: ", x); erro = String.valueOf(x.getMessage()); }
            Juncao p = j; String m = erro;
            Forja.TELA.post(() -> {
                e.fecha();
                if (e.parou && retoma) Passagem.falhou(c, null); else if (m != null && retoma) Passagem.falhou(c, m);
                if (e.parou || a.isFinishing() || a.isDestroyed()) return;
                if (m != null) new Sheet(a).setTitle("Não deu para trocar agora").setMessage(RecebeSaves.primeira(m) + ". O Forja continua onde estava.").setPositiveButton("OK", null).show();
                else if (retoma && p.faltaEspaco(para, jogos) == 0) copia(a, de, para, p, jogos);
                else mostra(a, de, para, p, nova, jogos);
            });
        });
    }

    private static void mostra(Activity a, File de, File para, Juncao j, boolean nova, boolean jogos) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        String la = noCartao(para) ? "no cartão" : "no aparelho", ca = noCartao(de) ? "no cartão" : "no aparelho";
        PUi.add(c, PUi.body(a, "O Forja passa a usar: " + caminho(para) + "."), 0);
        LinearLayout q = PUi.listCard(a);
        if (!nova) Tela.linha(q, "folder", "Já está lá", "A pasta Forja, com os jogos, os saves e os arquivos dela", null);
        long dados = j.bytes - j.bytesJogos;
        if (!j.itens.isEmpty() && dados > 0) Tela.linha(q, "saves", "Vai junto: " + Forja.tamanho(dados), "Saves, BIOS, chaves, dados de cada console, traduções, mods e jogos de Switch montados que faltam " + la, null);
        if (!j.jogos.isEmpty() && !jogos) Tela.linha(q, "folder_games", "Os jogos ficam " + ca, "O app continua a ler de lá. Dá para passar cada console depois", null);
        else if (!j.jogos.isEmpty()) Tela.linha(q, "folder_games", (j.jogos.size() == 1 ? "1 jogo falta " : j.jogos.size() + " jogos faltam ") + la, Forja.tamanho(j.bytesJogos) + ": " + lista(j.jogos, 8), null).value.setMaxLines(12);
        if (j.itens.isEmpty()) Tela.linha(q, "check", "Não falta nada", "As duas pastas têm os mesmos arquivos", null);
        PUi.add(c, q, 14);
        PUi.add(c, PUi.small(a, "Se um save for diferente nos dois lugares, vale o mais recente, e os dois ficam guardados. A pasta que está " + ca + " não é apagada." + (noCartao(para) ? " " + FICA : "")), 12);
        Sheet s = new Sheet(a).setTitle(noCartao(para) ? jogos ? "Passar tudo para o cartão SD?" : "Passar Sistema e Saves para o cartão SD?" : jogos ? "Trazer tudo para o aparelho?" : "Trazer Sistema e Saves para o aparelho?").setView(c).setNegativeButton("Agora não", null);
        long tudo = j.faltaEspaco(para, true), sem = j.faltaEspaco(para, false);
        if (sem > 0) { PUi.add(c, PUi.body(a, "Faltam " + Forja.tamanho(sem) + " livres " + la + "."), 12); s.setNegativeButton("Fechar", null).show(); return; }
        if (!jogos) { s.setPositiveButton("Passar", (d, w) -> copia(a, de, para, j, false)).show(); return; }
        if (tudo > 0) PUi.add(c, PUi.body(a, "Para levar os jogos que faltam, libere mais " + Forja.tamanho(tudo) + " " + la + ". Dá para trocar já e copiar esses jogos depois."), 12);
        if (tudo == 0) s.setPositiveButton("Trocar", (d, w) -> copia(a, de, para, j, true));
        if (!j.jogos.isEmpty()) { if (tudo == 0) s.setNeutralButton("Trocar sem levar esses jogos", (d, w) -> copia(a, de, para, j, false)); else s.setPositiveButton("Trocar sem levar esses jogos", (d, w) -> copia(a, de, para, j, false)); }
        s.show();
    }
    static final String FICA = "No aparelho ficam só o app, os ajustes, as capas e os sombreadores prontos do Wii e do GameCube: o app os lê o tempo todo, e ali eles abrem mais rápido.";
    private static String lista(TreeSet<String> l, int max) { List<String> x = new ArrayList<>(l); return String.join(", ", x.subList(0, Math.min(max, x.size()))) + (x.size() > max ? " e mais " + (x.size() - max) : ""); }
    private static String lista(java.util.Set<String> l, int max) { return lista(new TreeSet<>(l), max); }

    private static void copia(Activity a, File de, File para, Juncao j, boolean comJogos) {
        if (Vigia.aberto(a) || ForjaSwitch.montando()) { new Sheet(a).setTitle("Ainda não").setMessage("Feche o jogo que está aberto e tente de novo.").setPositiveButton("OK", null).show(); return; }
        Passagem.Corre e = Passagem.comeca(a, Passagem.TUDO, de, para, comJogos, java.util.EnumSet.noneOf(Pastas.Console.class), noCartao(para));
        Context c = a.getApplicationContext();
        SavesForja.depois(() -> {
            String erro = null; boolean foi = false;
            try {
                Juncao.prova(para);
                foi = j.copia(para, new SimpleDateFormat("yyyy-MM-dd HH'h'mm", Locale.ROOT).format(new Date()), comJogos, (f, t, x) -> e.anda(x == null ? "Terminando" : x.getName(), f, t));
                if (foi) {
                    e.diz("Terminando…");
                    try { Runtime.getRuntime().exec("sync").waitFor(); } catch (IOException | InterruptedException x) { /* o Android grava sozinho em seguida */ }
                    if (!para.isDirectory() && !para.mkdirs()) throw new IOException("não consegui criar a pasta " + para.getName());
                    Juncao.prova(para);   // um cartão com defeito costuma parar de aceitar gravações no meio
                    List<Mudanca.Passo> l = new ArrayList<>();
                    l.add(new Mudanca.Passo(de, para));
                    File x = AppStorage.root(c, de), y = AppStorage.root(c, para);
                    if (!x.equals(y)) for (String n : AppStorage.MOVES) l.add(new Mudanca.Passo(new File(x, n), new File(y, n)));
                    fechaOutros(c);
                    Onde.antesDaTroca(c, comJogos);
                    Mudanca.anota(diario(c), l);
                    termina(c);
                }
            } catch (IOException | RuntimeException x) { Log.w(Forja.TAG, "troca: ", x); erro = String.valueOf(x.getMessage()); }
            boolean ok = foi && erro == null; String m = erro;
            Passagem.acaba(e, ok, m);
            Forja.TELA.post(() -> {
                if (ok && !naTela(a) && Vigia.tela() == null) {   // com outro app na frente não dá para recomeçar: o Forja fecha, e abre já no lugar novo
                    Passagem.avisa(c, "Pronto: o Forja está " + (noCartao(para) ? "no cartão SD" : "no aparelho"));
                    Forja.TELA.postDelayed(() -> Process.killProcess(Process.myPid()), 500);
                    return;
                }
                if (ok) { recomeca(naTela(a) ? a : Vigia.tela()); return; }
                if (a.isFinishing() || a.isDestroyed()) return;
                new Sheet(a).setTitle(m == null ? "Parei no meio" : "Não deu para trocar").setMessage((m == null ? "" : RecebeSaves.primeira(m) + ". ") + "O Forja continua onde estava, e nada se perdeu. Para seguir do ponto em que parou, toque em Continuar, na tela inicial.").setPositiveButton("OK", null).show();
            });
        });
    }

    static boolean naTela(Activity a) { return !a.isFinishing() && !a.isDestroyed() && a.getWindow().getDecorView().getWindowVisibility() == android.view.View.VISIBLE; }

    /** O cartão não está aqui e a pessoa quer usar outra pasta: não há o que juntar */
    private static void semOutro(Activity a, File para) {
        new Sheet(a).setTitle("Usar esta pasta?").setMessage(caminho(para) + (Lugar.cartao(para) != null && Lugar.cartao(para).equals(Lugar.cartao(Lugar.raiz())) ? "." : ".\n\nOs jogos e os saves que só estão no cartão SD não aparecem até você voltar para ele. Nada é apagado. Quando o cartão voltar, troque de novo aqui, e o app junta os saves dos dois lugares."))
                .setPositiveButton("Usar", (d, w) -> usa(a, para)).setNegativeButton("Agora não", null).show();
    }
    private static void usa(Activity a, File para) {
        Context c = a.getApplicationContext();
        try {
            if (!para.isDirectory() && !para.mkdirs()) throw new IOException("não consegui criar a pasta");
            Juncao.prova(para);
            File x = AppStorage.root(c, Lugar.raiz()), y = AppStorage.root(c, para);
            List<Mudanca.Passo> l = new ArrayList<>();
            l.add(new Mudanca.Passo(Lugar.raiz(), para));
            if (!x.equals(y)) for (String n : AppStorage.MOVES) l.add(new Mudanca.Passo(new File(x, n), new File(y, n)));
            fechaOutros(c);
            Mudanca.anota(diario(c), l);
            termina(c);
            recomeca(a);
        } catch (IOException x) { new Sheet(a).setTitle("Não deu para trocar").setMessage(RecebeSaves.primeira(x.getMessage()) + ".").setPositiveButton("OK", null).show(); }
    }

    /** Os caminhos guardados no app passam a falar do lugar novo. Pode ser repetido do começo */
    private static void termina(Context c) {
        List<Mudanca.Passo> l = Mudanca.le(diario(c));
        if (l == null || l.isEmpty()) { diario(c).delete(); return; }
        File para = l.get(0).para;
        Passagem.limpa(c);
        LevaJogos.guardados(c, l, true);
        chaves(c, l);
        // o que há em cada jogo é o do lugar novo: o histórico olha tudo de novo, como numa instalação nova, e o mais recente entra
        SharedPreferences s = c.getSharedPreferences("forja_saves", Context.MODE_PRIVATE);
        SharedPreferences.Editor e = s.edit();
        for (String k : s.getAll().keySet()) if (k.startsWith("base ") || k.startsWith("marca ") || k.startsWith("outra ")) e.remove(k);
        e.putBoolean("mudou", true).commit();
        Forja.prefs(c).edit().remove("leva_oferecido").putString("lugar_recado", l.get(0).de.getPath()).putString("raiz_antes", l.get(0).de.getPath()).commit();
        try { Lugar.escolhe(c.getFilesDir(), para.equals(new File(Environment.getExternalStorageDirectory(), Pastas.RAIZ)) ? null : para); }
        catch (IOException x) { Log.w(Forja.TAG, "troca: " + x); return; }   // o diário fica, e o próximo começo tenta de novo
        diario(c).delete();
        Log.i(Forja.TAG, "a pasta Forja agora é " + para);
    }
    /** Os mods já instalados são lembrados pelo caminho, tamanho e hora do arquivo: no lugar novo a hora pode ser a da cópia */
    static void chaves(Context c, List<Mudanca.Passo> l) {
        SharedPreferences p = c.getSharedPreferences("forja_mods", Context.MODE_PRIVATE);
        SharedPreferences.Editor e = p.edit();
        Map<String, String> todas = new HashMap<>();
        for (Map.Entry<String, ?> x : p.getAll().entrySet()) if (x.getValue() instanceof String) todas.put(x.getKey(), (String) x.getValue());
        for (Map.Entry<String, String> x : todas.entrySet()) {
            String[] q = x.getKey().split("\\|");
            String n = q.length == 3 ? Mudanca.novo(q[0], l) : null;
            if (n == null || n.equals(q[0])) continue;
            File f = new File(n);
            if (f.isDirectory() || f.isFile() && String.valueOf(f.length()).equals(q[1])) e.putString(ForjaSwitch.marcaMod(f), x.getValue());
        }
        e.commit();
    }

    /** Os jogos guardados noutro processo escreveriam os ajustes antigos por cima. Nenhum está aberto (Vigia.aberto) */
    private static void fechaOutros(Context c) {
        List<ActivityManager.RunningAppProcessInfo> l = c.getSystemService(ActivityManager.class).getRunningAppProcesses();
        if (l != null) for (ActivityManager.RunningAppProcessInfo p : l) if (p.pid != Process.myPid() && p.uid == Process.myUid()) Process.killProcess(p.pid);
    }

    static void recomeca(Activity a) {
        a.startActivity(new Intent(a, Renasce.class).putExtra("pid", Process.myPid()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
    }

    /** Depois de trocar, uma vez: onde está agora e o que fazer com a pasta de antes */
    static void recado(Activity a) {
        String de = Forja.prefs(a).getString("lugar_recado", null);
        if (de == null) return;
        Forja.prefs(a).edit().remove("lugar_recado").apply();
        limpa(a.getApplicationContext());
        falando = true;
        Forja.TELA.post(() -> { if (!a.isFinishing() && !a.isDestroyed()) diz(a, de); else falando = false; });
    }
    /** O recado está na tela: a oferta de juntar os jogos espera ele sair */
    static volatile boolean falando;
    private static void diz(Activity a, String de) {
        boolean cartao = noCartao(Lugar.raiz());
        Sheet s = new Sheet(a).setTitle(cartao ? "O Forja está no cartão SD" : "O Forja está na memória do aparelho").setMessage("Sistema, Saves e tudo o que o app criar ficam em: " + caminho(Lugar.raiz()) + ".\n\n"
                + (cartao ? FICA + "\n\n" : "") + (new File(de).isDirectory() ? "A pasta de antes continua em: " + caminho(new File(de)) + ". Abra alguns jogos e veja se está tudo certo. Depois, para ter o espaço de volta, toque em Liberar espaço, nesta mesma página de Ajustes: o app só apaga o que está igual nos dois lugares." : ""))
                .setPositiveButton("OK", null);
        s.setOnDismissListener(d -> { falando = false; Context c = a.getApplicationContext(); Forja.FUNDO.execute(() -> { if (JogosPs2.varreu && JogosMais.varreu && Separa.lidas()) LevaJogos.oferece(c); }); });
        s.show();
    }

    /** Os jogos de Switch montados são do app e já estão inteiros no lugar novo: a cópia de antes, que a pessoa não consegue ver, sai */
    private static void limpa(Context c) {
        File aqui = new File(AppStorage.root(c), "packs");
        List<File> outros = new ArrayList<>();
        for (File f : c.getExternalFilesDirs(null)) if (f != null && !new File(f, "packs").equals(aqui)) outros.add(new File(f, "packs"));
        Forja.FUNDO.execute(() -> {
            for (File o : outros) { File[] l = o.listFiles(File::isDirectory); if (l != null) for (File d : l) if (inteiro(d, new File(aqui, d.getName()))) { AbreMais.apaga(d); d.delete(); Log.i(Forja.TAG, "montagem " + d.getName() + ": agora em " + aqui); } }
        });
    }
    private static boolean inteiro(File a, File b) {
        File[] l = a.listFiles();
        if (l == null || !b.isDirectory()) return false;
        for (File f : l) { File g = new File(b, f.getName()); if (f.isDirectory() ? !inteiro(f, g) : !f.getName().endsWith(".parte") && g.length() != f.length()) return false; }
        return true;
    }
}
