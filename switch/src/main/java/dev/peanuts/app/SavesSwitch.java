// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peanuts.app;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Os saves dos jogos de Switch para o histórico do Forja (app.forja.tela.SavesForja): onde estão, de quem são, e como um save entra sem risco (SaveStore) */
public final class SavesSwitch {
    private SavesSwitch() {}

    /** O save de um usuário num jogo que está na biblioteca */
    public static final class Save {
        public final String titulo, nome, usuario, quem; public final boolean aqui; final File pasta;
        Save(String titulo, String nome, String usuario, String quem, File pasta) { this(titulo, nome, usuario, quem, pasta, true); }
        Save(String titulo, String nome, String usuario, String quem, File pasta, boolean aqui) { this.aqui = aqui; this.titulo = titulo; this.nome = nome; this.usuario = usuario; this.quem = quem; this.pasta = pasta; }
        /** A parte do item: o usuário fixo do console, ou o código de outro */
        public String parte() { return usuario.equals(Users.FIRST) ? "principal" : usuario; }
    }

    public static List<Save> lista(Context c) {
        List<Save> out = new ArrayList<>();
        List<String> pastas = new ArrayList<>();
        for (Game g : Game.load(c)) {
            if (g.titleId == null || !g.titleId.matches("[0-9A-Fa-f]{16}")) continue;
            File base = Folders.save(c, g);
            if (base == null || pastas.contains(base.getPath())) continue;   // dois cartões do mesmo jogo
            pastas.add(base.getPath());
            jogo(c, out, Folders.saveId(g).toUpperCase(Locale.ROOT), g.name, base, true);
        }
        // Os jogos da biblioteca que ainda não foram montados: o save já espera por eles na pasta do jogo
        File[] l = app.forja.tela.Forja.PASTAS.porJogo(app.forja.core.Pastas.Console.SWITCH).listFiles(File::isDirectory);
        java.util.Set<String> agora = dev.peanuts.ui.ForjaSwitch.naBiblioteca;
        if (l != null) for (File d : l) {
            String t = app.forja.core.Pastas.chaveDe(d.getName());
            if (t == null || !t.matches("[0-9A-Fa-f]{16}")) continue;
            String s = SavePick.picked(k -> Prefs.folder(c, k), t.toUpperCase(Locale.ROOT), t.toUpperCase(Locale.ROOT));
            if (s == null || pastas.contains(s) || !new File(s).equals(new File(d, app.forja.core.Pastas.SAVES))) continue;
            pastas.add(s);
            jogo(c, out, t.toUpperCase(Locale.ROOT), d.getName().substring(0, d.getName().lastIndexOf('[')).trim(), new File(s), agora == null || agora.contains(t.toUpperCase(Locale.ROOT)));
        }
        return out;
    }
    private static void jogo(Context c, List<Save> out, String t, String nome, File base, boolean aqui) {
        out.add(new Save(t, nome, Users.FIRST, null, base, aqui));
        Map<String, String> nomes = new LinkedHashMap<>();
        for (Users.User u : Users.list(c)) if (!u.uid.equals(Users.FIRST)) nomes.put(u.uid, u.name);
        for (String u : UserSaveDirs.others(base).keySet()) nomes.putIfAbsent(u, "");
        for (Map.Entry<String, String> u : nomes.entrySet()) out.add(new Save(t, nome, u.getKey(), u.getValue(), Users.saveDir(base, u.getKey()), aqui));
    }

    /** Os saves que uma pasta guarda de um jogo, de todos os usuários */
    public static List<Save> daPasta(Context c, String titulo, File base) { List<Save> l = new ArrayList<>(); jogo(c, l, titulo.toUpperCase(Locale.ROOT), DefaultSaves.nome(c, titulo), base, true); return l; }

    /** O jogo está aberto, ou uma cópia ou restauração dele está em andamento */
    public static boolean emUso(Save s) { return SaveStore.inUse(s.pasta); }

    /** Os arquivos do save: main/… e, no do usuário fixo, device/…; marca é um arquivo vazio posto no lugar de cada pasta vazia, porque alguns jogos contam com ela */
    public static Map<String, File> arquivos(Save s, File marca) throws IOException {
        Map<String, File> m = new LinkedHashMap<>();
        if (SaveStore.pending(s.pasta)) SaveStore.recover(s.pasta);
        for (Map.Entry<String, File> p : partes(s).entrySet()) if (SaveStore.hasFiles(p.getValue())) junta(p.getValue(), p.getKey(), m, marca);
        return m;
    }
    private static Map<String, File> partes(Save s) {
        Map<String, File> m = new LinkedHashMap<>();
        m.put(SaveStore.MAIN, s.pasta);
        if (s.usuario.equals(Users.FIRST)) m.put(SaveStore.DEVICE, SaveStore.device(s.pasta));
        return m;
    }
    public static final String VAZIA = ".forja-pasta-vazia";
    private static void junta(File d, String rel, Map<String, File> m, File marca) {
        File[] l = d.listFiles();
        if (l == null) return;
        if (l.length == 0) { m.put(rel + "/" + VAZIA, marca); return; }
        for (File f : l) if (f.isDirectory()) junta(f, rel + "/" + f.getName(), m, marca); else m.put(rel + "/" + f.getName(), f);
    }

    /**
     * Troca o save pelo que está em de (main/ e device/), pelo caminho do próprio app: trava o save, confere cada arquivo, troca com um diário que resiste a uma
     * queda no meio. O que estava lá já está no histórico, então a cópia que essa troca faz por conta dela sai no fim. trabalho: uma pasta do app
     */
    public static void entra(Context c, Save s, File de, File trabalho) throws IOException {
        File main = new File(trabalho, "save"), dev = SaveStore.device(main), copias = new File(trabalho, "antes");
        tiraMarcas(de);
        if (!new File(de, SaveStore.MAIN).isDirectory() && !new File(de, SaveStore.MAIN).mkdirs()) throw new IOException("não consegui preparar o save");
        if (!new File(de, SaveStore.MAIN).renameTo(main)) throw new IOException("não consegui preparar o save");
        File d = new File(de, SaveStore.DEVICE);
        if (d.isDirectory() && !d.renameTo(dev)) throw new IOException("não consegui preparar o save");
        SaveStore.restore(main, s.pasta, copias, "forja");
        if (!s.usuario.equals(Users.FIRST)) Users.recebe(c, s.usuario, s.quem);
    }
    private static void tiraMarcas(File d) { File[] l = d.listFiles(); if (l != null) for (File f : l) if (f.isDirectory()) tiraMarcas(f); else if (f.getName().equals(VAZIA)) f.delete(); }

    /** O save de um usuário que só existe no outro aparelho, para um jogo que está neste */
    public static Save outro(Save doJogo, String usuario, String quem) { return new Save(doJogo.titulo, doJogo.nome, usuario, quem, Users.saveDir(doJogo.pasta, usuario), doJogo.aqui); }

    public static long jogado(Context c, String titulo) { dev.peanuts.launch.PlayLedger.Entry e = dev.peanuts.launch.PlayTime.of(c, titulo); return e == null ? 0 : e.ms; }
    public static void apaga(File d) { SaveStore.deleteTree(d); }
}
