// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import app.forja.core.Arrumador;
import app.forja.core.Cartucho;
import app.forja.core.Contrato;
import app.forja.core.Pastas;
import app.forja.core.Pastas.Console;
import app.forja.core.Patch;
import dev.peanuts.ui.Toasts;

/** Abrir um jogo de Super Nintendo, Nintendo 64, Wii U, GameCube, Wii, PSP ou PS Vita: tira do pacote, aplica a tradução escolhida e chama a atividade do núcleo, no processo dela */
final class AbreMais {
    private AbreMais() {}

    static String processo(Console c) { return c == Console.SNES ? ":snes" : c == Console.N64 ? ":n64" : c == Console.WIIU ? ":wiiu" : c == Console.PSP ? ":psp" : c == Console.VITA ? ":vita" : ":dolphin"; }
    static String atividade(Console c) { return c == Console.SNES ? Contrato.ATIVIDADE_SNES : c == Console.N64 ? Contrato.ATIVIDADE_N64 : c == Console.WIIU ? Contrato.ATIVIDADE_WIIU : c == Console.PSP ? Contrato.ATIVIDADE_PSP : c == Console.VITA ? Contrato.ATIVIDADE_VITA : Contrato.ATIVIDADE_DOLPHIN; }

    static boolean aberto(Context c, String processo) {
        List<ActivityManager.RunningAppProcessInfo> l = c.getSystemService(ActivityManager.class).getRunningAppProcesses();
        if (l != null) for (ActivityManager.RunningAppProcessInfo p : l) if ((c.getPackageName() + processo).equals(p.processName)) return true;
        return false;
    }

    /** Uma tela do Forja voltou à frente: quando o processo do jogo acabar, os saves dele entram no histórico e no arquivo de sincronização */
    static void voltou(Context c) { olha(c.getApplicationContext(), 0); }
    private static void olha(Context c, int vez) {
        String p = Forja.prefs(c).getString("mais_aberto", null);
        if (p == null || vez > 30) return;
        if (aberto(c, p)) { Forja.TELA.postDelayed(() -> olha(c, vez + 1), 1000); return; }
        Forja.prefs(c).edit().remove("mais_aberto").commit();
        if (p.equals(":wiiu")) WiiU.recupera();
        if (caiu(c, p)) Toasts.makeText(c, (p.equals(":wiiu") ? "O Wii U fechou sozinho. Ele ainda é experimental" : p.equals(":vita") ? "O PS Vita fechou sozinho. Ele ainda é experimental" : "O jogo fechou sozinho") + ". Os saves já guardados continuam na lista", Toast.LENGTH_LONG).show();
        SavesForja.passa(c, true);
        Forja.mudou();
    }

    /** O último fim deste processo foi uma queda, e não a pessoa saindo nem o Android liberando memória. Cada uma é dita uma vez */
    private static boolean caiu(Context c, String processo) {
        try {
            for (ApplicationExitInfo x : c.getSystemService(ActivityManager.class).getHistoricalProcessExitReasons(c.getPackageName(), 0, 12)) {
                if (!(c.getPackageName() + processo).equals(x.getProcessName())) continue;
                int r = x.getReason();
                if (r != ApplicationExitInfo.REASON_CRASH_NATIVE && r != ApplicationExitInfo.REASON_CRASH && r != ApplicationExitInfo.REASON_ANR) return false;
                if (Forja.prefs(c).getLong("queda" + processo, 0) == x.getTimestamp()) return false;
                Forja.prefs(c).edit().putLong("queda" + processo, x.getTimestamp()).apply();
                return true;
            }
        } catch (RuntimeException e) { Log.w(Forja.TAG, "quedas: " + e); }
        return false;
    }

    // ---- A versão: o original, ou uma tradução, um mod ou uma dublagem da pasta do jogo (IPS, BPS, xdelta, ou o jogo já pronto) ----

    static List<File> versoes(JogosMais.Jogo j) {
        List<File> l = new ArrayList<>();
        File d = j.pasta();
        if (d == null || j.console == Console.WIIU || j.console == Console.VITA) return l;   // nos dois, tudo o que está na pasta entra junto
        boolean dolphin = Dolphin.meu(j.console);
        for (String p : new String[] {Pastas.TRADUCOES, Pastas.DUBLAGEM, Pastas.MODS}) {
            if (dolphin) riivolution(new File(d, p), 0, l);
            for (File x : Arrumador.dentro(new File(d, p), 3)) {
                String n = x.getName();
                if (n.toLowerCase(Locale.ROOT).endsWith(".zip") && new File(x.getParentFile(), n.substring(0, n.length() - 4)).isDirectory()) continue;   // já aberto na pasta com o nome dele
                if (Patch.suporta(n) || (dolphin ? app.forja.core.DiscoNintendo.parece(n) : j.console == Console.PSP ? n.matches("(?i).*\\.(iso|cso|zso|chd)") : Cartucho.parece(n))) l.add(x);
            }
        }
        return l;
    }
    /** Uma pasta com riivolution/ dentro é um mod que entra por cima do disco, sem mudar o arquivo do jogo */
    private static void riivolution(File d, int fundo, List<File> out) {
        File[] l = d.listFiles(File::isDirectory);
        if (l == null) return;
        java.util.Arrays.sort(l);
        String[] x = new File(d, "riivolution").list((q, n) -> n.toLowerCase(Locale.ROOT).endsWith(".xml"));
        if (x != null && x.length > 0) { out.add(d); return; }
        if (fundo < 3) for (File f : l) if (!f.getName().startsWith(".")) riivolution(f, fundo + 1, out);
    }
    static String nome(File f) {
        File p = f.getParentFile();
        while (p != null && !p.getName().matches(Pastas.TRADUCOES + "|" + Pastas.DUBLAGEM + "|" + Pastas.MODS)) p = p.getParentFile();
        if (f.isDirectory()) return f.equals(p) ? "Mod da pasta " + f.getName() : p == null ? f.getName() : p.toPath().relativize(f.toPath()).getName(0).toString();
        String n = JogosPs2.limpo(f.getName());
        return p == null ? n : Arrumador.nome(p, f, n);
    }
    static File versao(Context c, JogosMais.Jogo j) {
        String v = Forja.prefs(c).getString("versao_" + j.id(), null);
        if (v != null) for (File f : versoes(j)) if (f.getPath().equals(v)) return f;
        return null;
    }
    static void versao(Context c, JogosMais.Jogo j, File f) { Forja.prefs(c).edit().putString("versao_" + j.id(), f == null ? null : f.getPath()).apply(); }

    /** Há um ponto de onde parou, na pasta do jogo */
    static boolean temPonto(JogosMais.Jogo j) { return quandoPonto(j) > 0; }

    /** Quando o ponto em que a pessoa parou foi guardado, 0 se não há um */
    static long quandoPonto(JogosMais.Jogo j) {
        if (j.console == Console.WIIU) { File f = WiiU.ponto(j.chave); return f.length() > 0 ? f.lastModified() : 0; }
        File d = j.pasta();
        File[] l = d == null ? null : new File(d, Pastas.SAVES + "/Estados").listFiles((x, n) -> n.startsWith("auto."));
        long t = 0;
        if (l != null) for (File f : l) t = Math.max(t, f.lastModified());
        return t;
    }

    static void joga(Activity a, JogosMais.Jogo j, boolean doInicio) {
        Partida.Espera e = new Partida.Espera(a, j.nome);
        Context c = a.getApplicationContext();
        File v = versao(a, j);
        Forja.FUNDO.execute(() -> {
            try {
                if (j.console == Console.VITA) vita(c, j);
                File jogo = j.console == Console.WIIU || j.console == Console.VITA || v != null && v.isDirectory() ? j.arquivo : Dolphin.meu(j.console) ? disco(c, j, v, e) : j.console == Console.PSP ? psp(c, j, v, e) : prepara(c, j, v, e);
                File pasta = Forja.PASTAS.criarJogo(j.console, j.nome, j.chave);
                Atualizar.arruma(j.console, pasta);
                boolean mod = v != null && v.isDirectory();
                Intent i = new Intent().setClassName(c.getPackageName(), atividade(j.console)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra(Contrato.JOGO, jogo.getPath()).putExtra(Contrato.PASTA, pasta.getPath()).putExtra(Contrato.SERIAL, j.chave).putExtra(Contrato.NOME, j.nome)
                        .putExtra(Contrato.RAIZ, Forja.PASTAS.raiz.getPath()).putExtra(Contrato.RECOMECA, doInicio);
                File capa = JogosMais.arquivoDaCapa(c, j);
                if (capa != null) i.putExtra(Contrato.CAPA, capa.getPath());
                if (Dolphin.meu(j.console)) {
                    dolphin(i, j, mod ? v : null);
                    File d2 = JogosMais.DISCO2.get(j.chave);
                    if (d2 != null) i.putExtra(Contrato.DISCO2, d2.getPath());
                }
                if (j.console == Console.VITA) { ArrayList<String> x = new ArrayList<>(); for (File f : JogosMais.EXTRAS_VITA.getOrDefault(j.chave, java.util.Collections.emptyList())) x.add(f.getPath()); i.putExtra(Contrato.EXTRAS, x); }
                Forja.TELA.post(() -> {
                    e.fecha();
                    if (a.isFinishing()) return;
                    if (!aberto(a, processo(j.console)) || !j.chave.equals(AbertoMais.qual(a, processo(j.console).substring(1)))) driver(a, i, j.console, j.chave, processo(j.console));
                    JogosMais.jogou(a, j);
                    Forja.prefs(a).edit().putString("mais_aberto", processo(j.console)).commit();
                    if (!aberto(a, processo(j.console)) || !doInicio && j.chave.equals(AbertoMais.qual(a, processo(j.console).substring(1)))) { a.startActivity(i); return; }   // fechado, ou aberto neste mesmo jogo: volta para ele
                    a.startActivity(i.setClassName(c.getPackageName(), Contrato.REABRE).putExtra(Contrato.ATIVIDADE, atividade(j.console)).putExtra(Contrato.PROCESSO, processo(j.console)));
                });
            } catch (Patch.Parou x) { Forja.TELA.post(e::fecha); }
            catch (IOException | RuntimeException | OutOfMemoryError x) {
                Log.w(Forja.TAG, j.id() + ": ", x);
                Forja.TELA.post(() -> { e.fecha(); Toasts.makeText(a, "Não deu para abrir " + j.nome + ": " + x.getMessage(), Toast.LENGTH_LONG).show(); });
            }
        });
    }

    /** O que já dá para saber antes de abrir um jogo de PS Vita */
    private static void vita(Context c, JogosMais.Jogo j) throws IOException {
        if (j.regiao.equals(JogosMais.PROTEGIDO)) throw new IOException(Cartucho.ext(j.arquivo.getName()).equals("pkg") ? "um .pkg ainda tem a proteção da loja, e o app não a tira" : "esta cópia ainda tem a proteção da loja (a pasta sce_pfs), e o app não a tira. Vale uma cópia já aberta do seu jogo");
        if (app.forja.core.PacoteVita.doConsole(j.chave) && Forja.sistema != null && Forja.sistema.pups.isEmpty() && !Vita.firmware("vs0")) throw new IOException("falta o firmware do PS Vita em Forja/Sistema. Veja em Ajustes, BIOS, chaves e firmware");
        Vita.anota(c, j.chave, j.nome);
    }

    /** O driver de vídeo que vale para este jogo vai no pedido. O motor abre só esse */
    static void driver(Context c, Intent i, Console k, String jogo, String processo) {
        if (!dev.peanuts.app.Drivers.tem(k)) return;
        dev.peanuts.app.Drivers.Abrir d = dev.peanuts.app.Drivers.paraAbrir(c, k, jogo, processo);
        i.putExtra(Contrato.DRIVER, d.pasta).putExtra(Contrato.DRIVER_ENV, d.ambiente);
        if (d.aviso != null) Toasts.makeText(c, d.aviso, Toast.LENGTH_LONG).show();
    }

    /** Os extras que toda tela do Dolphin quer */
    static Intent dolphin(Intent i, JogosMais.Jogo j, File mod) {
        String[] q = j.codigo.split("\\|");
        if (mod != null) i.putExtra(Contrato.MODS, mod.getPath());
        return i.putExtra(Contrato.CONSOLE, j.console.name()).putExtra(Contrato.DISCO, q.length == 2 ? Integer.parseInt(q[0]) : 0).putExtra(Contrato.REVISAO, q.length == 2 ? Integer.parseInt(q[1]) : 0);
    }

    /** O disco de GameCube ou de Wii: o próprio arquivo, o já traduzido, ou uma cópia com o patch, que só entra num ISO inteiro */
    private static File disco(Context c, JogosMais.Jogo j, File versao, Partida.Espera e) throws IOException {
        if (versao == null || !Patch.suporta(versao.getName())) return versao == null ? j.arquivo : versao;
        if (!Cartucho.ext(j.arquivo.getName()).matches("iso|gcm")) throw new IOException("este patch só entra no jogo em ISO. Converta o seu para ISO, ou use a tradução em pasta com riivolution");
        long m = j.arquivo.lastModified() ^ j.arquivo.length() * 31 ^ versao.lastModified() * 7 ^ versao.getPath().hashCode();
        File d = new File(c.getFilesDir(), "mais-prontos/" + j.id() + "/" + Long.toHexString(m)), f = new File(d, "jogo.iso"), t = new File(d, "jogo.parte");
        if (f.isFile()) return f;
        e.diz("Preparando o jogo…");
        apaga(d.getParentFile());
        if (!d.mkdirs()) throw new IOException("não consegui criar a pasta do jogo pronto");
        if (j.arquivo.length() + (300L << 20) > d.getUsableSpace()) throw new IOException("falta espaço: o jogo com o patch ocupa " + Forja.tamanho(j.arquivo.length()));
        Patch.aplicar(j.arquivo, versao, t, (x, y) -> { e.anda("Aplicando " + versao.getName(), x, y); return !e.parou; });
        if (!t.renameTo(f)) throw new IOException("não consegui guardar o jogo pronto");
        return f;
    }

    /** O disco de PSP: o próprio arquivo, ou uma cópia em ISO quando ele está num pacote, em ZSO, ou vai levar um patch */
    private static File psp(Context c, JogosMais.Jogo j, File versao, Partida.Espera e) throws IOException {
        boolean patch = versao != null && Patch.suporta(versao.getName());
        File fonte = versao != null && !patch ? versao : j.arquivo;
        boolean iso = Cartucho.ext(fonte.getName()).equals("iso");
        if (!patch && app.forja.core.DiscoPsp.direto(fonte.getName())) return fonte;
        if (patch && Cartucho.ext(fonte.getName()).equals("pbp")) throw new IOException("um patch só entra no jogo em disco (ISO, CSO ou CHD), e o seu está em PBP");
        long m = fonte.lastModified() ^ fonte.length() * 31 ^ (versao == null ? 0 : versao.lastModified() * 7 ^ versao.getPath().hashCode());
        File d = new File(c.getFilesDir(), "mais-prontos/" + j.id() + "/" + Long.toHexString(m));
        File[] pronto = new File(d, "certo").listFiles();
        if (pronto != null && pronto.length == 1) return pronto[0];
        e.diz("Preparando o jogo…");
        apaga(d.getParentFile());
        File area = new File(d, "area");
        if (!area.mkdirs()) throw new IOException("não consegui criar a pasta do jogo pronto");
        try {
            File base = patch && iso ? fonte : app.forja.core.DiscoPsp.solta(fonte, area, (x, t) -> { e.anda("Abrindo " + fonte.getName(), x, t); return !e.parou; }), f = base;
            if (patch) {
                if (!iso && !Cartucho.ext(base.getName()).equals("iso")) { File w = base; base = app.forja.core.DiscoPsp.solta(w, area, (x, t) -> !e.parou); w.delete(); }
                if (base.length() + (300L << 20) > d.getUsableSpace()) throw new IOException("falta espaço: o jogo com o patch ocupa " + Forja.tamanho(base.length()));
                f = new File(area, "com-patch.iso");
                Patch.aplicar(base, versao, f, (x, t) -> { e.anda("Aplicando " + versao.getName(), x, t); return !e.parou; });
                if (!base.equals(fonte)) base.delete();
            }
            if (!area.renameTo(new File(d, "certo"))) throw new IOException("não consegui guardar o jogo pronto");
            return new File(d, "certo/" + f.getName());
        } catch (IOException | RuntimeException x) { apaga(d.getParentFile()); throw x; }
    }

    /** O arquivo que o núcleo lê: o original quando ele já serve, senão uma cópia pronta no app, refeita quando o original muda. O nome é o do jogo, e o save do cartucho o segue */
    private static File prepara(Context c, JogosMais.Jogo j, File versao, Partida.Espera e) throws IOException {
        boolean patch = versao != null && Patch.suporta(versao.getName());
        File fonte = versao != null && !patch ? versao : j.arquivo;
        if (versao == null && j.console == Console.SNES && Cartucho.solto(fonte)) return fonte;
        if (versao == null && j.console == Console.N64 && Cartucho.solto(fonte) && fonte.getName().toLowerCase(Locale.ROOT).endsWith(".z64")) return fonte;
        String n = j.arquivo.getName();
        n = n.indexOf('.') > 0 ? n.substring(0, n.lastIndexOf('.')) : n;
        long m = fonte.lastModified() ^ fonte.length() * 31 ^ (versao == null ? 0 : versao.lastModified() * 7 ^ versao.getPath().hashCode());
        File d = new File(c.getFilesDir(), "mais-prontos/" + j.id() + "/" + Long.toHexString(m)), f = new File(d, n + (j.console == Console.SNES ? ".sfc" : ".z64"));
        if (f.isFile()) return f;
        e.diz("Preparando o jogo…");
        apaga(d.getParentFile());                     // a cópia de antes
        if (!patch) { Cartucho.grava(f, Cartucho.limpo(fonte)); return f; }
        File base = new File(d, "original");
        Cartucho.grava(base, Cartucho.limpo(fonte));
        try { Patch.aplicar(base, versao, f, (x, t) -> { e.anda("Aplicando " + versao.getName(), x, t); return !e.parou; }); } finally { base.delete(); }
        return f;
    }

    static void apaga(File d) {
        File[] l = d.listFiles();
        if (l != null) for (File f : l) { if (f.isDirectory()) apaga(f); f.delete(); }
    }
}
