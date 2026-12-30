// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.tela;

import android.app.Activity;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import app.forja.core.Arrumador;
import app.forja.core.Cartucho;
import app.forja.core.Pastas;
import app.forja.core.Patch;
import app.forja.core.SyncPs2;
import dev.peanuts.ui.ForjaSwitch;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;

/**
 * O botão Atualizar: lê de novo as pastas de todos os consoles, separa o que foi solto na pasta de cada jogo (Arrumador), instala o que é de instalar, e diz o que
 * entrou, em que jogo, e o que foi recusado, com o motivo. Uma recusa é tentada de novo a cada toque.
 */
public final class Atualizar {
    private Atualizar() {}

    public static final int JOGO = 0, UPDATE = 1, DLC = 2, MOD = 3, TRADUCAO = 4, DUBLAGEM = 5, TEXTURA = 6;
    private static final String[] ICONES = {"controller", "update", "dlc", "mods", "language", "sound", "picture"};

    /** Uma coisa achada nas pastas. erro: por que não entrou; dica: o que falta a pessoa fazer; montar: o jogo de Switch precisa ser montado de novo */
    public static final class Linha {
        final int tipo; final String chave, texto, jogo; public String erro, dica; public boolean montar;
        public Linha(int tipo, String chave, String texto, String jogo) { this.tipo = tipo; this.chave = chave; this.texto = texto; this.jogo = jogo; }
        public Linha erro(String e) { erro = e; return this; }
        public Linha dica(String d) { dica = d; return this; }
    }
    public static String marca(File f) { return f.getPath() + "|" + (f.isDirectory() ? 0 : f.length()) + "|" + f.lastModified(); }
    public static int tipo(String parte) {
        return parte.equals(Pastas.UPDATES) ? UPDATE : parte.equals(Pastas.DLC) ? DLC : parte.equals(Pastas.TRADUCOES) ? TRADUCAO : parte.equals(Pastas.DUBLAGEM) ? DUBLAGEM : parte.equals(Pastas.TEXTURAS) ? TEXTURA : MOD;
    }

    /** Separa o que foi solto na pasta de um jogo. Um de cada vez, venha do botão, da página do jogo ou da hora de abrir */
    public static synchronized List<Arrumador.Item> arruma(Pastas.Console c, File pasta) {
        if (pasta == null || !Forja.acesso()) return Collections.emptyList();
        List<Arrumador.Item> l = Arrumador.arruma(c, pasta);
        for (Arrumador.Item i : l) Log.i(Forja.TAG, pasta.getName() + ": " + i.arquivo.getName() + (i.erro == null ? " foi para " + i.parte : ": " + i.erro));
        return l;
    }
    /** O mesmo, fora da linha da tela; depois só é chamado quando algo mudou de lugar */
    static void arruma(Pastas.Console c, File pasta, Runnable depois) {
        if (pasta == null) return;
        Forja.FUNDO.execute(() -> { for (Arrumador.Item i : arruma(c, pasta)) if (i.erro == null) { Forja.TELA.post(depois); return; } });
    }

    private static boolean andando;

    static void toca(Activity a) {
        if (andando) return;
        andando = true;
        Partida.Espera e = new Partida.Espera(a, "Atualizando");
        e.diz("Lendo as pastas dos jogos…");
        JogosPs2.varre(a); JogosMais.varre(a);
        new Thread(() -> {
            List<Linha> l = new ArrayList<>();
            try {
                for (int i = 0; i < 1200 && (JogosPs2.varrendo || JogosMais.varrendo) && !e.parou; i++) Thread.sleep(100);
                for (JogosPs2.Jogo j : JogosPs2.lista) { if (e.parou) break; e.diz(j.nome); ps2(j, l); }
                for (JogosMais.Jogo j : JogosMais.lista) { if (e.parou) break; e.diz(j.nome); mais(j, l); }
                if (!e.parou) { e.diz("Lendo os jogos de Switch…"); ForjaSwitch.atualiza(a, l, e::diz); }
            } catch (InterruptedException | RuntimeException x) { Log.w(Forja.TAG, "atualizar: ", x); }
            boolean parou = e.parou;
            Set<String> antes = parou ? null : vistos(a);
            if (!parou) guarda(a, l);
            Forja.TELA.post(() -> {
                andando = false;
                e.fecha();
                if (a.isFinishing() || a.isDestroyed()) return;
                ForjaSwitch.rele(a);
                Forja.mudou();
                if (!parou) mostra(a, l, antes);
            });
        }, "forja-atualizar").start();
    }

    // ---- O que há na pasta de cada jogo ----

    private static void recusas(List<Arrumador.Item> it, String jogo, List<Linha> out) { for (Arrumador.Item i : it) if (i.erro != null) out.add(new Linha(MOD, marca(i.arquivo), i.arquivo.getName(), jogo).erro(i.erro)); }
    /** Os recusados já ditos pelo Arrumador não são ditos outra vez */
    private static Set<File> ditos(List<Arrumador.Item> it) { Set<File> s = new HashSet<>(); for (Arrumador.Item i : it) if (i.erro != null) s.add(i.arquivo); return s; }

    private static void ps2(JogosPs2.Jogo j, List<Linha> out) {
        String jogo = j.nome + " · PS2";
        out.add(new Linha(JOGO, "jogo|ps2|" + j.chave(), j.nome, j.ps1 ? "Jogo de PlayStation 1" : "Jogo de PS2"));
        File d = j.pasta();
        if (d == null) return;
        List<Arrumador.Item> it = arruma(Pastas.Console.PS2, d);
        recusas(it, jogo, out);
        Set<File> ja = ditos(it);
        for (SyncPs2.Versao v : SyncPs2.versoes(d)) { ja.add(v.arquivo); out.add(new Linha(v.nome.startsWith("Dub") ? DUBLAGEM : TRADUCAO, marca(v.arquivo), v.nome, jogo).dica("Para usar, escolha em Versão, na página do jogo")); }
        for (String p : new String[] {Pastas.MODS, Pastas.TRADUCOES, Pastas.DUBLAGEM}) for (File f : Arrumador.dentro(new File(d, p), 3)) {
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (ja.contains(f) || Arrumador.calado(f.getName()) || n.endsWith(".zip")) continue;
            if (n.endsWith(".pnach")) out.add(new Linha(tipo(p), marca(f), Arrumador.nome(new File(d, p), f, f.getName()), jogo));
            else if (n.matches(".*\\.(png|dds|ktx2|jpe?g|webp)")) { if (p.equals(Pastas.MODS)) out.add(new Linha(MOD, marca(f), f.getName(), jogo).erro("é uma imagem. Ponha na pasta Texturas do jogo")); }
            else if (!Patch.suporta(n) && !n.matches(".*\\.(cue|bin|mds|sub|iso)")) out.add(new Linha(MOD, marca(f), f.getName(), jogo).erro("este tipo de arquivo não serve para o PS2"));
        }
        imagens(new File(d, Pastas.TEXTURAS), jogo, out);
    }

    /** Um pacote de texturas é uma linha só, com quantos arquivos tem */
    private static void imagens(File t, String jogo, List<Linha> out) {
        File[] l = t.listFiles((x, n) -> !Arrumador.calado(n));
        if (l == null) return;
        Arrays.sort(l);
        int soltas = 0;
        for (File f : l) {
            if (f.isDirectory()) { int n = Arrumador.dentro(f, 10).size(); if (n > 0) out.add(new Linha(TEXTURA, marca(f), f.getName() + (n == 1 ? ", 1 arquivo" : ", " + n + " arquivos"), jogo).dica("Entra quando o jogo abrir")); }
            else if (f.getName().toLowerCase(Locale.ROOT).matches(".*\\.(zip|hts|htc)")) out.add(new Linha(TEXTURA, marca(f), f.getName(), jogo).dica("Entra quando o jogo abrir"));
            else soltas++;
        }
        if (soltas > 0) out.add(new Linha(TEXTURA, t.getPath() + "|" + soltas, soltas == 1 ? "1 imagem" : soltas + " imagens", jogo).dica("Entram quando o jogo abrir"));
    }

    private static void mais(JogosMais.Jogo j, List<Linha> out) {
        String jogo = j.nome + " · " + JogosMais.curto(j.console);
        out.add(new Linha(JOGO, "jogo|" + j.id(), j.nome, "Jogo de " + JogosMais.nome(j.console)));
        File d = j.pasta();
        if (d == null) return;
        List<Arrumador.Item> it = arruma(j.console, d);
        recusas(it, jogo, out);
        Set<File> ja = ditos(it);
        if (j.console == Pastas.Console.WIIU) {
            for (String p : new String[] {Pastas.UPDATES, Pastas.DLC, Pastas.MODS, Pastas.TRADUCOES, Pastas.DUBLAGEM}) {
                File[] l = new File(d, p).listFiles((x, n) -> !Arrumador.calado(n));
                if (l != null) for (File f : l) if (!ja.contains(f)) {
                    boolean extra = p.equals(Pastas.UPDATES) || p.equals(Pastas.DLC);
                    Linha x = new Linha(tipo(p), marca(f), f.getName(), jogo);
                    String e = Cartucho.ext(f.getName());
                    if (f.isDirectory() ? !tem(f, extra ? "meta.xml" : "rules.txt", 5) && !(extra && tem(f, "title.tmd", 5)) : !(extra ? e.matches("wua|wud|wux") : e.equals("zip")))
                        x.erro(extra ? "uma atualização ou DLC de Wii U entra em pasta, com code, content e meta, ou em WUA" : "um mod de Wii U precisa de um arquivo rules.txt, em pasta ou em ZIP");
                    else x.dica("Entra quando o jogo abrir");
                    out.add(x);
                }
            }
            return;
        }
        if (j.console == Pastas.Console.VITA) {
            for (String p : new String[] {Pastas.UPDATES, Pastas.DLC, Pastas.MODS, Pastas.TRADUCOES, Pastas.DUBLAGEM}) {
                File[] l = new File(d, p).listFiles((x, n) -> !Arrumador.calado(n));
                if (l != null) for (File f : l) if (!ja.contains(f)) {
                    Linha x = new Linha(tipo(p), marca(f), f.getName(), jogo);
                    String e = p.equals(Pastas.UPDATES) || p.equals(Pastas.DLC) ? vitaExtra(f, j.chave) : f.isDirectory() ? null : "um mod de PS Vita entra em pasta ou em ZIP, com os arquivos nas mesmas pastas do jogo";
                    if (e != null) x.erro(e); else x.dica("Entra quando o jogo abrir");
                    out.add(x);
                }
            }
            imagens(new File(d, Pastas.TEXTURAS), jogo, out);
            return;
        }
        for (File f : AbreMais.versoes(j)) {
            String p = d.toPath().relativize(f.toPath()).getName(0).toString();
            ja.add(f);
            out.add(new Linha(tipo(p), marca(f), AbreMais.nome(f), jogo).dica("Para usar, escolha em Versão, na página do jogo"));
        }
        for (String p : new String[] {Pastas.MODS, Pastas.TRADUCOES, Pastas.DUBLAGEM}) for (File f : Arrumador.dentro(new File(d, p), 3))
            if (!ja.contains(f) && !dentroDe(f, ja) && !Arrumador.calado(f.getName()) && !f.getName().toLowerCase(Locale.ROOT).endsWith(".zip")) out.add(new Linha(MOD, marca(f), f.getName(), jogo).erro("este tipo de arquivo não serve para o " + JogosMais.nome(j.console)));
        if (j.console == Pastas.Console.PSP) for (File f : Arrumador.dentro(new File(d, Pastas.DLC), 1)) {
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (!Arrumador.calado(n)) out.add(new Linha(n.equals("pboot.pbp") ? UPDATE : DLC, marca(f), n.equals("pboot.pbp") ? "Atualização do jogo" : f.getName(), jogo).dica("Entra quando o jogo abrir"));
        }
        if (j.console == Pastas.Console.N64 || j.console == Pastas.Console.PSP || Dolphin.meu(j.console)) imagens(new File(d, Pastas.TEXTURAS), jogo, out);
    }

    /** Por que esta atualização ou este DLC de PS Vita não serve; null quando serve */
    private static String vitaExtra(File f, String chave) {
        try {
            List<File> l = f.isDirectory() ? app.forja.core.PacoteVita.pastas(f) : Collections.singletonList(f);
            for (File x : l) {
                app.forja.core.PacoteVita p = app.forja.core.PacoteVita.ler(x);
                if (p == null) continue;
                return p.protegido ? "ainda tem a proteção da loja, e o app não a tira" : !p.chave.equals(chave) ? "é do jogo " + p.chave + ", e este é o " + chave : null;
            }
        } catch (IOException e) { return "não deu para ler: " + e.getMessage(); }
        return "uma atualização ou DLC de PS Vita entra em VPK, em ZIP ou na pasta com sce_sys";
    }

    /** Um arquivo de um mod em pasta: a linha dele é a da pasta */
    private static boolean dentroDe(File f, Set<File> l) { for (File p = f.getParentFile(); p != null; p = p.getParentFile()) if (l.contains(p)) return true; return false; }

    private static boolean tem(File d, String nome, int fundo) {
        File[] l = d.listFiles();
        if (l != null) for (File f : l) if (f.isDirectory() ? fundo > 0 && !f.getName().equals("content") && tem(f, nome, fundo - 1) : f.getName().equalsIgnoreCase(nome)) return true;
        return false;
    }

    // ---- O que já tinha sido dito ----

    private static File lista(Activity a) { return new File(a.getFilesDir(), "atualizar.txt"); }
    /** null: é a primeira vez */
    private static Set<String> vistos(Activity a) {
        try { return new HashSet<>(Files.readAllLines(lista(a).toPath(), StandardCharsets.UTF_8)); } catch (IOException | RuntimeException e) { return null; }
    }
    private static void guarda(Activity a, List<Linha> l) {
        Set<String> s = new LinkedHashSet<>();
        for (Linha x : l) if (x.erro == null) s.add(x.chave.replace('\n', ' '));
        try { Files.write(lista(a).toPath(), s, StandardCharsets.UTF_8); } catch (IOException e) { Log.w(Forja.TAG, "atualizar: " + e); }
    }

    // ---- O resumo ----

    private static void mostra(Activity a, List<Linha> l, Set<String> antes) {
        List<Linha> novas = new ArrayList<>(), nao = new ArrayList<>(), montar = new ArrayList<>();
        int[] n = new int[7];
        for (Linha x : l) {
            if (x.erro != null) { nao.add(x); continue; }
            if (x.montar) { montar.add(x); continue; }
            n[x.tipo]++;
            if (antes == null || !antes.contains(x.chave.replace('\n', ' '))) novas.add(x);
        }
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        parte(a, c, antes == null ? "O que há nas suas pastas" : "Entrou agora", novas);
        parte(a, c, "Falta montar", montar);
        parte(a, c, "Não entrou", nao);
        if (novas.isEmpty() && nao.isEmpty()) PUi.add(c, PUi.body(a, "Solte o arquivo na pasta do jogo, em Por jogo, dentro da pasta do console. Pode ser tudo junto: o app separa atualização, DLC, tradução, dublagem, mod e textura."), c.getChildCount() == 0 ? 0 : 16);
        int extras = n[MOD] + n[TRADUCAO] + n[DUBLAGEM] + n[TEXTURA];
        PUi.add(c, PUi.small(a, "No total: " + conta(n[JOGO], "jogo", "jogos") + ", " + conta(n[UPDATE], "atualização", "atualizações") + ", " + n[DLC] + " DLC, " + conta(extras, "mod, tradução ou textura", "mods, traduções e texturas") + "."), 16);
        String t = antes == null ? "Tudo conferido" : novas.isEmpty() ? nao.isEmpty() ? "Nada novo nas pastas" : "Nada novo entrou" : novas.size() == 1 ? "Entrou 1 novidade" : "Entraram " + novas.size() + " novidades";
        int k = Inicio.console(a);
        new Sheet(a).setTitle(t).setView(c).setPositiveButton("Fechar", null)
                .setNeutralButton("Abrir a pasta", (d, w) -> Forja.abrePasta(a, k == Inicio.TODOS ? Forja.PASTAS.raiz : Forja.PASTAS.porJogo(Inicio.de(k)))).show();
    }
    private static String conta(int n, String um, String varios) { return n + " " + (n == 1 ? um : varios); }

    private static void parte(Activity a, LinearLayout c, String titulo, List<Linha> l) {
        if (l.isEmpty()) return;
        PUi.add(c, PUi.section(a, titulo), c.getChildCount() == 0 ? 0 : 20);
        LinearLayout q = PUi.listCard(a);
        for (int i = 0; i < l.size() && i < 12; i++) {
            Linha x = l.get(i);
            Tela.linha(q, x.erro != null ? "warning" : ICONES[x.tipo], x.texto, x.jogo + (x.erro != null ? ". Motivo: " + x.erro : x.dica != null ? ". " + x.dica : ""), (View.OnClickListener) null).value.setMaxLines(8);
        }
        PUi.add(c, q, 8);
        if (l.size() > 12) PUi.add(c, PUi.small(a, "E mais " + (l.size() - 12)), 8);
    }
}
