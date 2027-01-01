// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peanuts.ui;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import app.forja.core.MontarOuEmular;
import dev.peanuts.PeanutsPrefs;
import dev.peanuts.build.BuildHistory;
import dev.peanuts.build.NspDirect;

/** Forja: Montar e Emular na página de um jogo de Switch (MontarOuEmular), com os arquivos que a biblioteca achou e os da última montagem */
final class ForjaMontar {
    private ForjaMontar() {}
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("forja_montar", Context.MODE_PRIVATE); }
    private static String id(String titulo) { return titulo.toUpperCase(java.util.Locale.ROOT); }

    /** O arquivo do console de um jogo, que é o que o emulador abre. null quando só há a cópia montada, ou uma pasta de cópia */
    static File original(LibraryScanner.Title t) {
        if (t == null || t.base == null) return null;
        if (t.base.isDirect()) {
            try { File f = NspDirect.read(t.base.file).base; return f != null && f.isFile() ? f : null; } catch (java.io.IOException e) { return null; }
        }
        if (t.base.needsImport() || t.base.plainNsp) return t.base.file.isFile() ? t.base.file : null;
        for (LibraryScanner.Source s : t.originals) if (s.file.isFile()) return s.file;
        return null;
    }

    /** Os arquivos deste jogo que uma montagem lê agora. A cópia que a própria montagem faz não conta: ela não é arquivo novo */
    private static Set<String> arquivos(Context c, LibraryScanner.Title t) {
        Set<File> l = new LinkedHashSet<>();
        if (t.base != null && t.base.isDirect()) {
            try {
                NspDirect.Manifest m = NspDirect.read(t.base.file);
                l.add(m.base); l.add(m.update);
                for (NspDirect.Aoc x : m.aoc.values()) l.add(x.file);
            } catch (java.io.IOException e) { }   // sem a lista dela, ficam os arquivos que a biblioteca achou
        } else if (t.base != null && (t.base.needsImport() || t.base.plainNsp)) l.add(t.base.file);
        List<LibraryScanner.Source> fontes = new ArrayList<>(t.originals);
        fontes.addAll(t.updates); fontes.addAll(t.dlcs);
        for (LibraryScanner.Source s : fontes) if (s.needsImport()) l.add(s.file);
        for (String d : PeanutsPrefs.chosenDlc(c, t.titleId)) l.add(new File(d));
        Set<String> s = MontarOuEmular.linhas(l);
        s.addAll(MontarOuEmular.daPasta(app.forja.tela.Forja.PASTAS.achar(app.forja.core.Pastas.Console.SWITCH, id(t.titleId))));
        return s;
    }
    /** Os arquivos, e o que também decide se uma montagem recusada pode ser aceita: a versão e as DLC escolhidas, o app e a receita */
    private static Set<String> tentativa(Context c, LibraryScanner.Title t, long versao, java.util.Collection<String> semDlc) {
        Set<String> s = arquivos(c, t);
        s.add("?versão " + versao);
        s.add("?fora " + new TreeSet<>(semDlc));
        s.add("?app " + app(c));
        s.add("?receita " + dev.peanuts.build.Kits.version(c, t.titleId));
        return s;
    }
    private static long app(Context c) { try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode(); } catch (android.content.pm.PackageManager.NameNotFoundException e) { return 0; } }
    static long versao(LibraryScanner.Title t, LibraryScanner.Source atualizacao) { return atualizacao != null ? atualizacao.version : LibraryScanner.baseVersion(t); }

    /** Uma montagem começou, ou entrou na fila: com estes arquivos */
    static void comecou(Context c, String titulo) {
        LibraryScanner.Title t = GameSheet.titleOf(titulo);
        if (t == null) return;
        prefs(c).edit().putStringSet(id(titulo), tentativa(c, t, versao(t, LibraryScanner.update(c, t)), GameSheet.choice(c, t).without)).apply();
    }

    /** A última montagem parou por causa dos arquivos, e eles ainda são os mesmos */
    static boolean recusou(Context c, LibraryScanner.Title t, BuildHistory.Record parou, LibraryScanner.Source atualizacao) {
        if (parou == null || parou.companionOnly() || !MontarOuEmular.recusa(parou.code)) return false;
        return !MontarOuEmular.mudou(prefs(c).getStringSet(id(t.titleId), null), tentativa(c, t, versao(t, atualizacao), GameSheet.choice(c, t).without));
    }

    /** O que chegou a um jogo montado depois da montagem dele. Uma atualização que a receita não conhece não conta: ela não montaria */
    static Set<String> novos(Context c, LibraryScanner.Title t) {
        Set<String> antes = prefs(c).getStringSet(id(t.titleId), null), agora = arquivos(c, t);
        if (antes == null) {   // montado antes desta versão do app: conta daqui para a frente
            prefs(c).edit().putStringSet(id(t.titleId), agora).apply();
            return new TreeSet<>();
        }
        Set<String> s = MontarOuEmular.novos(antes, agora);
        for (LibraryScanner.Source u : t.updates) if (!t.profileBuilds.containsKey(u.version)) s.remove(MontarOuEmular.linha(u.file));
        return s;
    }
}
