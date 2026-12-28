package dev.peanuts.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.widget.Button;
import android.widget.LinearLayout;

import dev.peanuts.PeanutsPrefs;
import dev.peanuts.app.R;
import dev.peanuts.build.PnkFeedClient;
import dev.peanuts.build.PnkStore;

/**
 * The questions about a build kit or a companion, all of one shape: an icon and a title, the game and version it is about, a sentence, a card for what matters
 * most, a switch where the player vouches for a file, and up to three buttons with the safe choice in yellow.
 */
final class KitAsk {
    private final Activity a;
    private final Sheet sheet;
    private final Sheet.Body box;
    private PUi.Setting trust;
    private Runnable gone;

    KitAsk(Activity a, String icon, String title, CharSequence sub) {
        this.a = a;
        box = new Sheet.Body(a);
        if (sub != null) box.group(PUi.small(a, sub));
        sheet = new Sheet(a).icon(icon).setTitle(title).setView(box);
    }

    KitAsk say(CharSequence s) { box.add(PUi.body(a, s), 8); return this; }
    KitAsk note(CharSequence s) { box.add(PUi.small(a, s), 12); return this; }

    /** good: a head in green, else a warning's in yellow on the warning tint */
    KitAsk card(boolean good, String head, CharSequence text) {
        LinearLayout c = PUi.inner(a, good ? R.color.pn_tint : R.color.pn_warn_tint);
        c.addView(PUi.text(a, head, 13, good ? R.color.pn_leaf : R.color.pn_accent, 700));
        PUi.add(c, PUi.body(a, text), 2);
        box.add(c, 12);
        return this;
    }

    /** What the versions after `from` changed, newest first, each kind under its heading */
    KitAsk changes(PnkFeedClient.FeedEntry e, String from) {
        java.util.List<dev.peanuts.build.KitNotes.Note> notes = new java.util.ArrayList<>();
        for (PnkFeedClient.KitVersion v : e.versions)
            if (v.usable && (from == null || PnkStore.compareVersions(v.version, from) > 0)) notes.addAll(v.notes);
        if (!notes.isEmpty()) box.add(KitsUi.version(a, null, null, notes, false), 12);
        return this;
    }

    /** The player vouches for the file: the yes stays off until this is on */
    KitAsk trust() {
        trust = new PUi.Setting(a, "", "Confio neste arquivo", null).value("Só este arquivo. O app pergunta para cada um").toggle(a, false, (b, on) -> Feel.toggled(b, on));
        trust.view.setOnClickListener(v -> trust.toggle.toggle());
        Icons.tile((android.widget.TextView) trust.view.getChildAt(0), "info");
        box.row(trust.view);
        return this;
    }

    /** Runs when the dialog goes without its yes or its middle button: by the no, by Back or a tap beside it */
    KitAsk gone(Runnable r) { gone = r; return this; }

    /** Each button's word and what it does (null: only closes). Back and a tap beside the dialog do nothing but close it */
    AlertDialog show(String yes, Runnable r, String mid, Runnable m, String no, Runnable n) {
        boolean[] answered = {false};
        sheet.setPositiveButton(yes, (d, w) -> { answered[0] = true; if (r != null) r.run(); });
        if (mid != null) sheet.setNeutralButton(mid, (d, w) -> { answered[0] = true; if (m != null) m.run(); });
        if (no != null) sheet.setNegativeButton(no, n == null ? null : (d, w) -> n.run());
        sheet.setOnDismissListener(d -> { if (!answered[0] && gone != null) gone.run(); });
        AlertDialog d = sheet.show();
        if (trust != null) {
            Button b = d.getButton(AlertDialog.BUTTON_POSITIVE);
            enable(b, false);
            trust.toggle.setOnCheckedChangeListener((x, on) -> { Feel.toggled(x, on); enable(b, on); });
        }
        return d;
    }

    private static void enable(Button b, boolean on) { b.setEnabled(on); b.setAlpha(on ? 1f : 0.42f); }

    static final String UNSIGNED = "Ele pode mudar os ajustes e as listas de shaders deste jogo. Não pode mudar o código do jogo: o app recusa isso sem assinatura.";

    /** A kit that was hardly tried says so before it is put in place; go runs at once for any other */
    static void get(Activity a, KitShelf.Item i, dev.peanuts.build.KitRun.Says says, String version, Runnable go) {
        if (i.companion || says == null || !says.asks()) { go.run(); return; }
        dev.peanuts.build.KitStage stage = says.stage;
        boolean broken = stage == dev.peanuts.build.KitStage.BROKEN;
        new KitAsk(a, "kit", broken ? says.here() ? "Este jogo ainda não roda aqui" : "Este jogo ainda não roda" : stage == dev.peanuts.build.KitStage.UNTESTED ? "Este kit não foi testado" : "Este kit é experimental", i.name + ", kit de montagem " + version)
                .say(broken && says.here() ? "Foi testado em " + says.run.where() + ", como o seu, e não rodou." + (says.instead == null ? "" : " Funciona com " + dev.peanuts.build.KitRun.driverWord(says.instead.driver) + ": escolha esse driver para o jogo antes.") : stage.words)
                .card(false, "O que pode acontecer", "O jogo pode não ser montado, não abrir ou aparecer errado. Você pode tirar o kit quando quiser.")
                .show("Agora não", null, null, null, "Pegar assim mesmo", go);
    }

    // ---- A file's kit or companion, and the project's own is there now ----

    static void signed(Activity a, KitShelf.Item i, Runnable again) {
        Context c = a.getApplicationContext();
        if (i.companion) {
            new KitAsk(a, "companion", "O catálogo agora tem este app de segunda tela", i.name + ", segunda tela " + i.next)
                    .say("Você usa um que veio de arquivo. O catálogo agora tem um para este jogo, e o app consegue conferir.")
                    .card(true, "Se você trocar", "As atualizações dele aparecem aqui. O seu arquivo fica no aparelho, então dá para voltar.")
                    .show("Trocar", () -> KitRow.start(a, i, null), null, null, "Manter o meu arquivo", () -> { PeanutsPrefs.companionKept(c, i.titleId, i.next); if (again != null) again.run(); });
            return;
        }
        boolean higher = i.have != null && PnkStore.compareVersions(i.have, i.next) > 0;
        new KitAsk(a, "kit", "O kit assinado chegou", i.name + ", kit de montagem " + i.next)
                .say(higher ? "O seu arquivo diz ser " + i.have + ", o kit assinado é " + i.next + ". O número de um kit de arquivo é escolhido por quem fez, então não diz qual é mais novo."
                        : "Você usa um kit que veio de arquivo. Agora existe um conferido e assinado para este jogo.")
                .card(true, "Se você trocar", "As atualizações vêm sozinhas. O seu arquivo fica no aparelho, então dá para voltar.")
                .card(false, "Se você mantiver o seu arquivo", "O app só pergunta de novo quando houver um kit assinado mais novo.")
                .show("Trocar", () -> { KitRow.start(a, i, e -> { if (e == null) switched(a, i); }); fetching(a, "Trocando para o kit assinado", i.name + ", kit de montagem " + i.next, i.key()); }, null, null, "Manter o meu arquivo", () -> keep(a, i, again));
    }

    /** The steps of a signed kit on its way in, as KitWork says them; they close with it, and what comes after says how it ended */
    static void fetching(Activity a, String title, String sub, String key) {
        if (KitWork.of(key) == null) return;
        Steps s = new Steps(a, "kit", title, sub, "O kit que você tem continua em uso até este ficar completo.", () -> { KitWork.Step w = KitWork.of(key); if (w != null) w.stop = true; }, "Baixando o kit assinado", "Conferindo a assinatura e colocando no lugar");
        Runnable[] on = new Runnable[1];
        on[0] = () -> {
            KitWork.Step w = KitWork.of(key);
            if (w == null || !w.runs() || s.closed()) { KitWork.unlisten(on[0]); s.close(); } else if (w.checking) s.to(1);
        };
        KitWork.listen(on[0]);
        on[0].run();
    }

    private static void keep(Activity a, KitShelf.Item i, Runnable again) {
        Context c = a.getApplicationContext();
        new Thread(() -> {
            PnkFeedClient.hold(c, i.titleId, i.next);
            a.runOnUiThread(() -> { KitsUi.kitChanged(); if (again != null) again.run(); });
        }, "kit-keep").start();
    }

    /** After the switch: the build is asked for only when the signed kit is another than the file */
    private static void switched(Activity a, KitShelf.Item i) {
        if (a.isFinishing() || a.isDestroyed()) return;
        LibraryScanner.Title t = KitShelf.titleOf(a, i.titleId);
        boolean built = t != null && t.status == LibraryScanner.Status.READY && t.packDir != null, changed = built && PnkStore.changedSince(a, i.titleId, t.packDir);
        KitAsk q = new KitAsk(a, "check", built && !changed ? "O seu kit agora é assinado" : "Você agora usa o kit assinado", i.name + ", kit de montagem " + i.next);
        if (!changed) q.say(built ? "O kit assinado é igual ao seu arquivo, então não é preciso montar nada de novo." : "A próxima montagem usa ele.").show("OK", null, null, null, null, null);
        else q.say("Ele é diferente do seu arquivo, então monte o jogo de novo para usar. Os seus saves ficam.").show("Montar o jogo", () -> build(a, i.titleId), null, null, "Depois", null);
    }

    /** The game's own page, at its Build area */
    static void build(Activity a, String titleId) {
        if (a instanceof KitsPage) ((KitsPage) a).build(titleId); else dev.peanuts.app.GamePagePort.openBuild(a, titleId);
    }

    // ---- Remove ----

    static void remove(Activity a, KitShelf.Item i, Runnable again) {
        Context c = a.getApplicationContext();
        KitAsk q = new KitAsk(a, "trash", i.companion ? "Tirar o app da segunda tela?" : "Tirar este kit?", i.name + ", " + (i.companion ? "companion " : "kit de montagem ") + KitShelf.number(i.have));
        if (i.companion) q.say("Ele é apagado deste aparelho. O jogo e os saves ficam.").note("O catálogo pode instalar de novo quando quiser.");
        else {
            boolean own = Upstream.profiles().containsKey(i.titleId) && ("\n" + dev.peanuts.app.BuildConfig.NX_PROFILES).contains("\n" + i.titleId + "\t");
            q.say("O jogo que você montou continua funcionando. " + (own ? "A próxima montagem usa o que o próprio app traz." : "Para montar de novo você precisa de um kit."))
                    .note(i.file() ? "Ele sai do app. A sua cópia do arquivo não é tocada." : "Dá para baixar de novo quando quiser.");
        }
        q.show("Tirar", () -> new Thread(() -> {
            String failed = null;
            try {
                if (i.companion) CompanionPort.remove(i.root, i.pack, c);
                else if (!KitWork.remove(c, i.titleId)) failed = "Não foi possível tirar o kit.";
            } catch (java.io.IOException | RuntimeException e) { failed = KitWork.words(e); }
            String why = failed;
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                if (why != null) { Feel.refused(a); new Sheet(a).setTitle("Não foi tirado").setMessage(why).setPositiveButton("OK", null).show(); }
                if (!i.companion) KitsUi.kitChanged();
                if (again != null) again.run();
            });
        }, "kit-remove").start(), null, null, "Cancelar", null);
    }
}
