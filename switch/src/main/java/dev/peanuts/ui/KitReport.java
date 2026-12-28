package dev.peanuts.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.widget.Toast;

import dev.peanuts.app.BuildConfig;
import dev.peanuts.app.GpuHere;
import dev.peanuts.build.KitRun;
import dev.peanuts.build.KitTestReport;
import dev.peanuts.build.PnkStore;
import dev.peanuts.launch.PlayLedger;
import dev.peanuts.launch.PlayTime;

/** "Report how it runs…" in a game's Help: one question, and the app writes the test report for the game's build kit. The player sends it; the app sends nothing itself */
public final class KitReport {
    private KitReport() {}

    public static void open(Activity a, String titleId, String name) {
        String[] words = new String[KitTestReport.ANSWERS.length];
        for (int i = 0; i < words.length; i++) words[i] = KitTestReport.ANSWERS[i][0];
        new Sheet(a).setTitle("How does it run?").setItems(words, (d, k) -> {
            Context c = a.getApplicationContext();
            new Thread(() -> {
                String text = text(c, titleId, name, KitTestReport.ANSWERS[k][1]);
                a.runOnUiThread(() -> { if (!a.isFinishing() && !a.isDestroyed()) show(a, name, text); });
            }, "kit-report").start();
        }).setNegativeButton("Cancel", null).show();
    }

    private static String text(Context c, String titleId, String name, String status) {
        LibraryScanner.Title t = KitShelf.titleOf(c, titleId);
        KitRun.Phone me = KitPhone.of(c, titleId);
        PlayLedger.Entry played = PlayTime.of(c, titleId);
        return KitTestReport.block(name, titleId, GpuHere.device(), me.gpu, KitTestReport.driver(me.driver, GpuHere.label(c, titleId)), KitShelf.gameVersion(t),
                KitTestReport.kitVersion(PnkStore.builtWith(t == null ? null : t.packDir)), BuildConfig.VERSION_NAME, status, played == null ? 0 : played.lastRun,
                new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(new java.util.Date(played == null || played.last <= 0 ? System.currentTimeMillis() : played.last)));
    }

    /** Forja: o relatório é da pessoa. Não vai para o formulário do Peanuts, que não atende um app modificado */
    private static void show(Activity a, String name, String text) {
        new Sheet(a).icon("share").setTitle("Relatório de " + name).setMessage("Fala da sua última partida. Fica só com você: copie e mande para quem for ajudar.\n\n" + text)
                .setPositiveButton("Copiar", (d, w) -> { copy(a, text); Toasts.makeText(a, "Copiado", Toast.LENGTH_SHORT).show(); })
                .setNegativeButton("Fechar", null).show();
    }

    private static void copy(Context c, String text) { c.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Test report", text)); }
}
