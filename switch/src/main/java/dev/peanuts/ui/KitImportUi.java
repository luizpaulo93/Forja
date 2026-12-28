package dev.peanuts.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

import dev.peanuts.build.Kits;
import dev.peanuts.build.PnkStore;

/**
 * Use a kit file… (peanuts-docs/development/BUILD-KITS.md): the system's file picker for a `.pnk` kit archive or legacy build/mod kit `.zip`,
 * for a phone without internet. A `.pnk` kit goes the way of Import a file ({@link KitFile}); a `.zip` one through `Kits.importFile`. The pick comes back through MainActivity.onActivityResult → LibrarySettings.result → {@link #result}.
 */
public final class KitImportUi {
    private KitImportUi() {}

    static final int REQ_KIT = 91;
    private static Runnable after;   // what a kit that was taken goes on with (the build card's: build the game)
    private static Runnable ended;   // the end of the pick, taken or not (an install that waits for it: ModKitGet)

    public static void pick(Activity a, Runnable afterTaken) { pick(a, afterTaken, null); }

    static void pick(Activity a, Runnable afterTaken, Runnable atEnd) {
        ended = atEnd;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[] {"application/zip", "application/x-zip-compressed", "application/octet-stream"});
        try { after = afterTaken; a.startActivityForResult(i, REQ_KIT); }
        catch (android.content.ActivityNotFoundException e) { after = null; Toasts.makeText(a, "Este aparelho não tem seletor de arquivos.", Toast.LENGTH_LONG).show(); end(); }
    }

    /** Opens the file picker for a kit of one game (null: of any): Import a file's own way (KitFile) */
    public static void pickPnk(Activity a, String expectedTitleId, Runnable afterInstalled) { KitFile.pick(a, false, expectedTitleId, afterInstalled); }

    private static void end() { Runnable r = ended; ended = null; if (r != null) r.run(); }

    /** LibrarySettings.result: true when the request was this picker's */
    static boolean result(Activity a, int request, int result, Intent data) {
        if (request != REQ_KIT) return false;
        Runnable then = after;
        after = null;
        if (result != Activity.RESULT_OK || data == null || data.getData() == null) { end(); return true; }
        Uri u = data.getData();
        String file = displayName(a, u);
        if (PnkStore.isRejectedRawProfileName(file)) {
            showRawProfileRejected(a, KitImportUi::end);
            return true;
        }
        if (PnkStore.isPnkFileName(file)) {
            KitFile.take(a, u, () -> { if (then != null) then.run(); end(); });
            return true;
        }
        boolean explicitZip = file != null && file.toLowerCase(Locale.ROOT).endsWith(".zip");
        new Thread(() -> {
            String error = null;
            Kits.Taken taken = null;
            if (!explicitZip) {
                Context app = a.getApplicationContext();
                File staged = new File(PnkStore.stagingDir(app), "import-" + System.nanoTime() + ".tmp");
                try {
                    try (InputStream in = a.getContentResolver().openInputStream(u)) {
                        if (in == null) throw new IOException("Não foi possível abrir este arquivo.");
                        PnkStore.stageStream(in, staged, PnkStore.MAX_PNK_BYTES);
                    }
                    if (PnkStore.isRawProfileMagic(staged)) {
                        PnkStore.deleteQuietly(staged);
                        a.runOnUiThread(() -> {
                            if (a.isFinishing() || a.isDestroyed()) { end(); return; }
                            showRawProfileRejected(a, KitImportUi::end);
                        });
                        return;
                    }
                    if (PnkStore.isPnkArchive(staged)) {
                        a.runOnUiThread(() -> KitFile.take(a, u, () -> { if (then != null) then.run(); end(); }));   // a .pnk under another name
                        return;
                    }
                    try (InputStream in = new FileInputStream(staged)) {
                        taken = Kits.importFile(a, in);
                    }
                } catch (IOException | SecurityException e) {
                    android.util.Log.w("peanuts", "kit import failed: " + e);
                    error = e.getMessage() == null ? "Não foi possível ler este arquivo." : e.getMessage();
                } catch (RuntimeException e) {   // a provider's or a broken file's own failure: said, never the end of the app
                    android.util.Log.w("peanuts", "kit import failed: " + e);
                    error = "Não foi possível ler este arquivo.";
                } finally {
                    PnkStore.deleteQuietly(staged);
                }
            } else {
                try (InputStream in = a.getContentResolver().openInputStream(u)) {
                    if (in == null) throw new IOException("Não foi possível abrir este arquivo.");
                    taken = Kits.importFile(a, in);
                } catch (IOException | SecurityException e) {
                    error = e.getMessage() == null ? "Não foi possível ler este arquivo." : e.getMessage();
                } catch (RuntimeException e) {   // a provider's or a broken file's own failure: said, never the end of the app
                    error = "Não foi possível ler este arquivo.";
                }
            }
            String why = error;
            boolean checked = taken != null && taken.checked;
            Kits.Taken got = taken;
            dev.peanuts.build.ModKits.Kit mod = taken == null ? null : taken.mod;
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) { end(); return; }
                if (why != null) { Feel.refused(a); new Sheet(a).setTitle("O arquivo de kit não foi usado").setMessage(why).setPositiveButton("OK", null).setOnDismissListener(d -> end()).show(); return; }
                if (got != null && got.ask != null) { ask(a, got.ask, file, then); return; }   // an unsigned kit: the player's yes first, then (end) the rest
                if (got != null && mod == null) Library.kitsChanged();   // an unsigned kit used, or a checked one that ended it: the cover's mark at once
                if (mod != null) Toasts.makeText(a, "Kit de mod " + mod.version + " conferido. Mods e trapaças do jogo oferece para o mod.", Toast.LENGTH_LONG).show();
                else if (got != null && got.unsigned) Toasts.makeText(a, "Kit sem assinatura em uso. Você já disse sim a este arquivo.", Toast.LENGTH_LONG).show();
                else if (checked) Toasts.makeText(a, "Kit conferido. As montagens deste jogo usam ele.", Toast.LENGTH_LONG).show();
                else new Sheet(a).setTitle("Não conferido")
                        .setMessage("Este kit não está em nenhuma lista, então o app não sabe de onde ele vem. Ele não traz código e só muda as tabelas "
                                + "do jogo; as montagens usam e avisam no cartão. Ajustes › App › Kits de montagem para de usar.")
                        .setPositiveButton("OK", null).show();
                if (then != null) then.run();
                end();
            });
        }, "kit-import").start();
        return true;
    }

    private static void showRawProfileRejected(Activity a, Runnable onDone) {
        Feel.refused(a);
        Sheet s = new Sheet(a).setTitle("O arquivo de kit não foi usado")
                .setMessage("Escolha um arquivo de kit .pnk.")
                .setPositiveButton("OK", null);
        if (onDone != null) s.setOnDismissListener(d -> onDone.run());
        s.show();
    }

    /** What the player reads when a kit is not used: the library's own reason (pnk's error message), with a word of what to do for the few that need one */
    static String userErrorMessage(String code, String message, Throwable error) {
        if ("native_unavailable".equals(code)) return "Esta versão do app não lê kits .pnk.";
        if ("tier_gate".equals(code)) return "Este kit não é assinado.";
        if ("needs_newer_app".equals(code)) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("newer app, (\\d[\\w.-]*) or later").matcher(message == null ? "" : message);   // (pnk-crates' sentence)
            return "Este kit precisa de " + (m.find() ? "Forja " + m.group(1) + " ou mais novo" : "um app mais novo") + ". Atualize o app e tente de novo.";
        }
        if (message != null && !message.trim().isEmpty()) return "Este kit não foi usado: " + message.trim();
        if (error instanceof SecurityException) return "O app não conseguiu ler o arquivo escolhido.";
        if (error instanceof IOException) return "Não foi possível ler ou abrir este arquivo.";
        return "Este arquivo de kit não pôde ser usado.";
    }

    /**
     * Allow unsigned build kits is on and no release names this kit file: the question, naming the file, kit.tsv's version and source, and the game. Yes is
     * remembered for this exact file (its SHA-256, Kits.acceptUnsigned), never for every kit; No drops the file and changes nothing
     */
    private static void ask(Activity a, Kits.Unsigned u, String file, Runnable then) {
        String game = u.adds ? u.name : Upstream.profiles().getOrDefault(u.titleId, u.name);
        StringBuilder m = new StringBuilder();
        m.append("Arquivo: ").append(file == null ? "um arquivo de kit" : file).append('\n');
        if (!u.version.isEmpty()) m.append("Versão: ").append(u.version).append('\n');
        if (!u.source.isEmpty()) m.append("Origem: ").append(u.source).append('\n');
        m.append("Jogo: ").append(game).append(" (").append(u.titleId).append(")\n");
        m.append("SHA-256: ").append(u.sha256, 0, 12).append("…\n\n");
        m.append(u.adds ? "Esta versão do app não tem este jogo. O kit acrescenta, e ele aparece na próxima vez que o app abrir. "
                : "As montagens deste jogo usam este kit em vez do assinado, e isso pode mudar como ele roda. ");
        m.append(KitsUi.UNSIGNED_WARNING);
        android.content.Context app = a.getApplicationContext();
        new Sheet(a).setTitle("Usar um kit sem assinatura?").setMessage(m)
                .setPositiveButton("Usar este kit", (d, w) -> new Thread(() -> {
                    String err = null;
                    try { Kits.acceptUnsigned(app, u.sha256); } catch (IOException e) { err = e.getMessage(); }
                    String said = err;
                    a.runOnUiThread(() -> {
                        if (a.isFinishing() || a.isDestroyed()) { end(); return; }
                        if (said != null) { Feel.refused(a); new Sheet(a).setTitle("O arquivo de kit não foi usado").setMessage(said).setPositiveButton("OK", null).setOnDismissListener(x -> end()).show(); return; }
                        Library.kitsChanged();   // the game's cover says Unsigned kit at once
                        Toasts.makeText(a, u.adds ? "Kit sem assinatura em uso. Feche e abra o app para ver " + game + "." : "Kit sem assinatura em uso. As montagens de " + game + " usam ele.", Toast.LENGTH_LONG).show();
                        if (then != null) then.run();
                        end();
                    });
                }, "kit-yes").start())
                .setNegativeButton("Cancelar", (d, w) -> { Kits.declineUnsigned(app, u.sha256); end(); })
                .setOnCancelListener(d -> { Kits.declineUnsigned(app, u.sha256); end(); })
                .show();
    }

    /** The picked file's name as the picker shows it, null when the provider gives none */
    private static String displayName(Activity a, Uri u) {
        try (android.database.Cursor c = a.getContentResolver().query(u, new String[] {android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            return c != null && c.moveToFirst() ? c.getString(0) : null;
        } catch (RuntimeException e) { return null; }
    }
}
