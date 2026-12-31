// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peanuts.ui;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import app.forja.tela.Forja;
import dev.peanuts.PeanutsPrefs;
import dev.peanuts.build.NspDirect;

/**
 * O jogo de Switch montado e o arquivo original dele. O padrão é ficar só o montado: ele roda, e é montado de novo, sem o original, que a pessoa pode apagar ou guardar em outro
 * lugar. Quem prefere não gastar o espaço da cópia fica só com o original, que então precisa continuar onde está. Aqui nada é apagado sem um toque e uma confirmação.
 */
public final class ForjaMontado {
    private ForjaMontado() {}
    private static final String NOVOS = "montados_novos";

    /** Roda sozinho: a cópia montada e o que foi preparado dela estão no lugar */
    static boolean sozinho(LibraryScanner.Title t) {
        return t != null && t.status == LibraryScanner.Status.READY && t.base != null && t.base.isNup() && !t.base.plainNsp && t.base.file.isFile() && t.base.file.length() > 0
                && t.packDir != null && t.packDir.isDirectory();
    }
    /** Os originais de um jogo que já roda sozinho e que nenhum outro jogo lê direto */
    static List<File> originais(LibraryScanner.Title t) {
        List<File> l = new ArrayList<>();
        if (!sozinho(t)) return l;
        Set<String> lidos = new HashSet<>();
        for (LibraryScanner.Title x : Library.titlesNow()) if (x.base != null && x.base.isDirect()) lidos.addAll(NspDirect.referencedFiles(x.base.file));
        for (LibraryScanner.Source s : t.originals) if (s.file.isFile() && !lidos.contains(NspDirect.canon(s.file)) && !l.contains(s.file)) l.add(s.file);
        return l;
    }
    private static String nome(LibraryScanner.Title t) { return t.name == null || t.name.isEmpty() ? "O jogo" : t.name; }
    private static String nomes(List<File> l) {
        long n = 0;
        StringBuilder b = new StringBuilder();
        for (File f : l) { n += f.length(); b.append(b.length() == 0 ? "" : ", ").append(f.getName()); }
        return b + " (" + Forja.tamanho(n) + ")";
    }
    /** O original está na mesma pasta da cópia montada: quem apagasse a pasta levaria os dois */
    private static String juntos(LibraryScanner.Title t, List<File> l) {
        for (File f : l) if (f.getParentFile() != null && f.getParentFile().equals(t.base.file.getParentFile())) return " Tire só o arquivo, e não a pasta: a cópia montada está nela também.";
        return "";
    }

    // ---- Na página do jogo ----

    /** O arquivo com que o jogo abre não está mais lá */
    static boolean falta(String jogo) {
        if (jogo == null || jogo.isEmpty()) return false;
        File f = new File(jogo);
        return !f.exists() || !faltam(f).isEmpty();
    }
    private static List<File> faltam(File jogo) { return NspDirect.isDirect(jogo) ? NspDirect.missingFiles(jogo) : new ArrayList<>(); }

    /** Na página do jogo, antes dos cartões dela: o arquivo que falta, ou que o original já pode sair. O resto do assunto fica em Montar */
    static void naPagina(Activity a, LinearLayout box, GamePage.Facts f, boolean falta) {
        Library lib = Library.now();
        LibraryScanner.Title t = lib == null || f.titleId == null ? null : lib.title(f.titleId);
        if (t == null || t.base == null || lib.building(f.titleId)) return;
        if (falta) {
            List<File> l = faltam(new File(f.gameDir));
            if (l.isEmpty() && t.base.file.exists()) return;   // o original está aqui: o botão da página já é o de montar
            sumiu(a, box, 14, t, l, () -> { Library.removeEntry(a, f.gameDir); if (f.close != null) f.close.run(); });
        } else if (!originais(t).isEmpty()) pronto(a, box, 14, t, f.again, () -> {});
    }

    /** Antes de montar: o que vai ficar no aparelho. podeDireto: o porquê de este jogo não poder ficar só com o original, ou nulo */
    static void escolha(Activity a, LinearLayout box, int gap, String naoPode, Runnable refaz) {
        LinearLayout c = PUi.card(a);
        PUi.add(c, PUi.heading(a, "Depois de montar, o que fica?"), 0);
        boolean direto = PeanutsPrefs.directNsp(a);
        PUi.Segmented s = new PUi.Segmented(a, new String[] {"Só o montado", "Só o original"}, direto ? 1 : 0, i -> { if ((i == 1) != direto) { PeanutsPrefs.directNsp(a, i == 1); refaz.run(); } });
        PUi.add(c, s, 10);
        PUi.add(c, PUi.small(a, !direto ? "O app faz a cópia de que o jogo precisa. Pronta, ela roda sozinha, e você pode apagar o original ou guardar em outro lugar. Uma atualização futura precisa dele."
                : naoPode != null ? naoPode : "O jogo lê o arquivo original, sem fazer cópia. Gasta menos espaço, mas esse arquivo precisa continuar onde está."), 8);
        PUi.add(c, PUi.small(a, "A escolha vale também para os próximos jogos."), 4);
        PUi.add(box, c, gap);
    }

    /** Um jogo pronto: se já dá para tirar o original */
    static void pronto(Activity a, LinearLayout box, int gap, LibraryScanner.Title t, Runnable refaz, Runnable monta) {
        LinearLayout c = PUi.card(a);
        if (t.base != null && t.base.isDirect()) {
            List<File> l = new ArrayList<>();
            try { l.add(NspDirect.read(t.base.file).base); } catch (java.io.IOException | RuntimeException e) { return; }
            PUi.add(c, PUi.heading(a, "Este jogo usa o arquivo original"), 0);
            PUi.add(c, PUi.small(a, "Deixe " + nomes(l) + " onde está. Se ele sair, o jogo não abre."), 6);
            PUi.add(c, PUi.button(a, "Fazer a cópia montada", PUi.Kind.TONAL, v -> new Sheet(a).setTitle("Fazer a cópia montada?")
                    .setMessage("O app monta o jogo com uma cópia própria. Quando ela ficar pronta, o original não é mais necessário para jogar. Precisa de espaço para mais uma cópia do jogo.")
                    .setPositiveButton("Montar", (d, w) -> { PeanutsPrefs.directNsp(a, false); monta.run(); }).setNegativeButton("Agora não", null).show()), 12);
        } else {
            if (!sozinho(t)) return;
            List<File> l = originais(t);
            if (l.isEmpty()) {
                PUi.add(c, PUi.heading(a, "Este jogo roda sozinho"), 0);
                PUi.add(c, PUi.small(a, "A cópia montada está completa e não precisa do arquivo original."), 6);
            } else {
                PUi.add(c, PUi.heading(a, "Já pode tirar o original"), 0);
                PUi.add(c, PUi.small(a, nome(t) + " roda com a cópia montada, sem " + nomes(l) + ". Apague ou guarde em outro lugar. Uma atualização futura precisa dele." + juntos(t, l)), 6);
                PUi.add(c, PUi.pair(a, PUi.button(a, "Abrir a pasta", PUi.Kind.TONAL, v -> Forja.abrePasta(a, l.get(0).getParentFile())),
                        PUi.button(a, "Apagar", PUi.Kind.QUIET, v -> apaga(a, t, l, refaz))), 12);
            }
        }
        PUi.add(box, c, gap);
    }

    /** O arquivo que o jogo usa sumiu: qual é, o que fazer, e o jogo continua na lista */
    static void sumiu(Activity a, LinearLayout box, int gap, LibraryScanner.Title t, List<File> faltam, Runnable tira) {
        LinearLayout c = PUi.card(a);
        boolean montado = t.base != null && t.base.isNup() && !t.base.plainNsp;
        PUi.add(c, PUi.heading(a, "Falta um arquivo deste jogo"), 0);
        StringBuilder q = new StringBuilder();
        for (File f : faltam) q.append(q.length() == 0 ? "" : ", ").append(f.getName());
        if (q.length() == 0 && t.base != null) q.append(t.base.file.getName());
        PUi.add(c, PUi.small(a, (montado ? "A cópia montada (" + q + ") não está mais na pasta dela. Ponha o XCI ou NSP do jogo em Forja/Jogos e toque em Atualizar: o app monta de novo."
                : "O jogo usa " + q + ", que saiu do lugar. Ponha o arquivo de volta em Forja/Jogos e toque em Atualizar.") + " Os saves continuam guardados."), 6);
        PUi.add(c, PUi.pair(a, PUi.button(a, "Abrir Jogos", PUi.Kind.TONAL, v -> Forja.abrePasta(a, Forja.PASTAS.tudo())), PUi.button(a, "Tirar da lista", PUi.Kind.QUIET, v -> new Sheet(a).setTitle("Tirar da lista?")
                .setMessage("Só o nome sai da lista. Os saves ficam, e o jogo volta quando o arquivo dele voltar.").setPositiveButton("Tirar", (d, w) -> tira.run()).setNegativeButton("Cancelar", null).show())), 12);
        PUi.add(box, c, gap);
    }

    // ---- Apagar, com a confirmação ----

    static void apaga(Activity a, LibraryScanner.Title t, List<File> l, Runnable depois) {
        PUi.confirmDanger(a, l.size() == 1 ? "Apagar o original?" : "Apagar os originais?", nomes(l) + (l.size() == 1 ? " é apagado" : " são apagados") + " deste aparelho. " + nome(t) + " continua rodando com a cópia montada, com os saves. "
                + "Para pôr uma atualização depois, você vai precisar do original de novo: se não tem outra cópia, guarde uma antes.", "Apagar", () -> new Thread(() -> {
            LibraryScanner.icon(a, t);   // a capa fica com o montado antes de a fonte dela sair
            int n = 0;
            for (File f : l) if (sozinho(t) && f.isFile() && f.delete()) n++;   // o montado conferido de novo, logo antes
            int feitos = n;
            new Handler(Looper.getMainLooper()).post(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                Toasts.makeText(a, feitos == l.size() ? "Pronto. O jogo agora fica só com o montado" : "Não deu para apagar " + (feitos == 0 ? "o original" : "tudo"), Toast.LENGTH_LONG).show();
                Library.rescan(a);
                if (depois != null) depois.run();
            });
        }, "forja-original").start());
    }

    // ---- Quando a montagem acaba ----

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("forja-montado", Context.MODE_PRIVATE); }
    /** BuildService: este jogo acabou de ficar pronto. A pergunta aparece uma vez, na próxima vez que a lista for lida com o app na frente */
    public static void montou(Context c, String titleId) {
        Set<String> s = new HashSet<>(prefs(c).getStringSet(NOVOS, new HashSet<>()));
        if (s.add(titleId)) prefs(c).edit().putStringSet(NOVOS, s).commit();
    }
    static void pergunta(Activity a, List<LibraryScanner.Title> titulos) { pergunta(a, titulos, 0); }
    private static void pergunta(Activity a, List<LibraryScanner.Title> titulos, int vez) {
        Set<String> s = new HashSet<>(prefs(a).getStringSet(NOVOS, new HashSet<>()));
        if (s.isEmpty() || a.isFinishing() || a.isDestroyed()) return;
        // ao abrir o app a lista pode ficar pronta antes da janela, ou há outra pergunta na frente
        if (!a.hasWindowFocus()) { if (vez < 60) new Handler(Looper.getMainLooper()).postDelayed(() -> pergunta(a, titulos, vez + 1), 1000); return; }
        for (LibraryScanner.Title t : titulos) {
            if (!s.contains(t.titleId) || t.status != LibraryScanner.Status.READY) continue;
            s.remove(t.titleId);
            prefs(a).edit().putStringSet(NOVOS, s).apply();
            List<File> l = originais(t);
            android.util.Log.i("Forja", "montado: " + t.titleId + ", originais " + l);
            if (l.isEmpty()) continue;   // lê o original direto, ou ele já não está aqui
            new Sheet(a).setTitle(nome(t) + " está montado").setMessage("Ele já roda sem o arquivo original, " + nomes(l) + ". Quer ficar só com o montado?\n\nPara guardar o original em outro lugar, abra a pasta e mova o arquivo. "
                    + "Uma atualização futura precisa dele." + juntos(t, l))
                    .setPositiveButton("Só o montado", (d, w) -> apaga(a, t, l, null)).setNeutralButton("Abrir a pasta", (d, w) -> Forja.abrePasta(a, l.get(0).getParentFile())).setNegativeButton("Deixar os dois", null).show();
            return;
        }
    }
}
