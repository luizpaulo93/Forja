package dev.peanuts.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import dev.peanuts.PeanutsPrefs;
import dev.peanuts.build.Kits;
import dev.peanuts.build.OldKit;
import dev.peanuts.build.PnkFeedClient;
import dev.peanuts.build.PnkImporter;
import dev.peanuts.build.PnkStore;
import dev.peanuts.companion.CompanionFile;
import dev.peanuts.companion.CompanionImport;

/**
 * Import a file: a .pnk kit, an older .zip kit or a companion's .dsmod.zip from this device. What the file is, is read from what it holds, never from its name,
 * so a companion picked on the Build kits page is still installed. Each way ends in a dialog that says what is true now: in place, already here, or why the file
 * cannot be used. A kit nobody signed asks each time, and a signed one of the same game is offered first.
 */
final class KitFile {
    static final int REQ = 97;
    private static final long MAX_BYTES = 512L << 20;   // the largest companion is a few MB, a kit is refused above 64 MB by its own reader
    private static final String PREFS = "kit_file", TITLE = "title_id";
    private static Runnable after;

    private KitFile() {}

    /** Opens Android's file picker. titleId: only a kit or companion of that game (null: any); then: runs once something changed */
    static void pick(Activity a, boolean companions, String titleId, Runnable then) {
        after = then;
        a.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(TITLE, titleId).apply();   // Android may end the app while its picker shows
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, companions ? new String[] {"application/zip", "application/x-zip-compressed", "application/x-zip", "application/octet-stream"}
                        : new String[] {"application/octet-stream", "application/zip", "*/*"});
        try { a.startActivityForResult(i, REQ); }
        catch (android.content.ActivityNotFoundException e) { Toasts.makeText(a, "Este aparelho não tem seletor de arquivos.", Toast.LENGTH_LONG).show(); }
    }

    /** An activity's onActivityResult: true when the request was this picker's */
    static boolean result(Activity a, int request, int result, Intent data) {
        if (request != REQ) return false;
        Runnable then = after;
        after = null;
        String id = a.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(TITLE, null);
        if (result == Activity.RESULT_OK && data != null && data.getData() != null) new Import(a, id, then).read(data.getData());
        return true;
    }

    /** A picked file whose picker was another's (Use a kit file) */
    static void take(Activity a, Uri u, Runnable then) { new Import(a, null, then).read(u); }

    /** What a file holds */
    enum What { PNK, OLD_KIT, MOD_KIT, COMPANION, DAMAGED, OTHER }

    static What what(File f) {
        try {
            if (PnkStore.isRawProfileMagic(f)) return What.OTHER;
            if (!zip(f)) return What.OTHER;
        } catch (IOException e) { return What.DAMAGED; }
        try (ZipFile z = new ZipFile(f)) {
            boolean pnk = false, tsv = false, companion = false;
            for (Enumeration<? extends ZipEntry> en = z.entries(); en.hasMoreElements(); ) {
                String n = en.nextElement().getName();
                if (n.equals("kit.toml")) pnk = true;
                else if (n.equals("kit.tsv")) tsv = true;
                else if (n.equals("dualscreen/manifest.json")) companion = true;
            }
            return pnk ? What.PNK : companion ? What.COMPANION : !tsv ? What.OTHER : OldKit.titleId(f) != null ? What.OLD_KIT : What.MOD_KIT;
        } catch (IOException | RuntimeException e) { return What.DAMAGED; }   // RuntimeException: an entry name that is not UTF-8
    }

    private static boolean zip(File f) throws IOException {
        try (InputStream in = new java.io.FileInputStream(f)) { return in.read() == 'P' && in.read() == 'K'; }
    }

    /** One file on its way in */
    private static final class Import {
        private final Activity a;
        private final Context app;
        private final String wanted;
        private final Runnable then;
        private String fileName = "";
        private File file;
        private Steps steps;
        private volatile boolean stopped;

        Import(Activity a, String wanted, Runnable then) { this.a = a; app = a.getApplicationContext(); this.wanted = wanted; this.then = then; }

        // ---- The parts every way shares ----

        /** A question about the file: whichever way it closes without a yes, the file is dropped */
        private KitAsk ask(String icon, String title, String sub) { return new KitAsk(a, icon, title, sub).gone(this::drop); }
        private void ui(Runnable r) { a.runOnUiThread(() -> { if (a.isFinishing() || a.isDestroyed()) drop(); else r.run(); }); }
        private void drop() { File f = file; file = null; if (f != null) new Thread(() -> PnkStore.deleteQuietly(f), "kit-file-drop").start(); }
        private void step(int n) { ui(() -> { if (steps != null && !steps.closed()) steps.to(n); }); }
        private void work(Work w) {
            new Thread(() -> {
                try { w.run(); }
                catch (PnkImporter.PnkException e) { ui(() -> cannot(e)); }
                catch (IOException | RuntimeException | LinkageError e) {
                    android.util.Log.w("peanuts", "kit file " + fileName + ": " + e);
                    if (!stopped) ui(() -> { closeSteps(); drop(); Feel.refused(a); ask("warning", "O arquivo não foi usado", fileName).say(KitWork.words(e)).note(NOTHING).show("OK", null, null, null, null, null); });
                }
            }, "kit-file").start();
        }
        private interface Work { void run() throws IOException, PnkImporter.PnkException; }
        private void closeSteps() { if (steps != null) steps.close(); steps = null; }
        private void open(String icon, String title, String sub, String note, boolean cancel, String... s) { closeSteps(); steps = new Steps(a, icon, title, sub, note, cancel ? () -> { stopped = true; drop(); } : null, s); }

        private static final String NOTHING = "Nada mudou neste aparelho.";

        private void no(String title, String sub, String say) {
            closeSteps();
            drop();
            Feel.refused(a);
            ask("warning", title, sub).say(say).note(NOTHING).show("OK", null, null, null, null, null);
        }

        /** The file itself is no good: another one can be picked at once */
        private void pickAnother(String title, String say) {
            closeSteps();
            drop();
            Feel.refused(a);
            ask("warning", title, fileName).say(say).note(NOTHING).show("Escolher outro arquivo", () -> pick(a, false, wanted, then), null, null, "OK", null);
        }

        private void cannot(PnkImporter.PnkException e) {
            android.util.Log.w("peanuts", "kit file " + fileName + " [" + e.code + "]: " + e.getMessage());
            if (stopped) return;
            if ("code".equals(e.code)) no("Este kit não pode ser usado", fileName, "Ele traz código. Um kit só pode trazer tabelas e ajustes.");
            else no("Este arquivo não pode ser usado", fileName, KitImportUi.userErrorMessage(e.code, e.getMessage(), e));
        }

        /** The kit or companion is in place: Home, the pages and the feed's answers are read again */
        private void changed(boolean kit) {
            if (kit) { KitsUi.kitChanged(); Library.rescan(a, then); } else if (then != null) then.run();
        }

        // ---- Reading ----

        void read(Uri u) {
            String shown = CompanionImport.displayName(a, u);
            fileName = shown == null ? "O arquivo escolhido" : shown;
            open("folder", "Conferindo o arquivo", fileName, null, true, "Lendo o arquivo", "Conferindo cada parte dele", "Procurando um assinado para este jogo");
            work(() -> {
                File f = new File(PnkStore.stagingDir(app), "import-" + System.nanoTime() + ".tmp");
                file = f;
                try (InputStream in = app.getContentResolver().openInputStream(u)) {
                    if (in == null) throw new IOException("Não foi possível abrir o arquivo.");
                    PnkStore.stageStream(in, f, MAX_BYTES);
                } catch (SecurityException e) { throw new IOException("O app não tem permissão para ler este arquivo."); }
                if (stopped) { drop(); return; }
                step(1);
                What w = what(f);
                switch (w) {
                    case PNK: kit(f); break;
                    case OLD_KIT: older(f, OldKit.titleId(f)); break;
                    case MOD_KIT: mod(f); break;
                    case COMPANION: companion(f, false); break;
                    case DAMAGED: ui(() -> pickAnother("Este arquivo está danificado", "Não dá para ler até o fim. Copie ou baixe de novo.")); break;
                    default: ui(() -> pickAnother("Isto não é um kit nem um app de segunda tela", "Kits de montagem terminam em .pnk, os antigos em .zip, e os apps de segunda tela em .dsmod.zip."));
                }
            });
        }

        private boolean another(String id, String name) {
            if (wanted == null || wanted.equalsIgnoreCase(id)) return false;
            String want = name(wanted);
            ui(() -> no("Este é de outro jogo", fileName, "É para " + name + ", não para " + want + "."));
            return true;
        }

        private static String name(String id) {
            String[] s = Library.scannedGame(id.toUpperCase(Locale.ROOT));
            return s != null && s.length > 0 && !s[0].isEmpty() ? s[0] : Upstream.profiles().getOrDefault(id.toUpperCase(Locale.ROOT), id);
        }

        // ---- A .pnk kit ----

        private void kit(File f) throws IOException, PnkImporter.PnkException {
            if (f.length() > PnkStore.MAX_PNK_BYTES) throw new IOException("É maior do que qualquer kit pode ser.");
            PnkImporter.ProbeResult p = new PnkImporter().probeKit(f);
            String id = p.titleId.toUpperCase(Locale.ROOT);
            if (another(id, p.name)) return;
            boolean signed = p.tier.level < 2;
            if (!signed) {
                String why = Kits.pnkCodeProblem(app, f, id, p.tier.level);
                if (why != null) {
                    android.util.Log.w("peanuts", "kit file " + fileName + ": " + why);
                    ui(() -> no("Este kit não pode ser usado", p.name + ", kit de montagem " + p.version, "Ele muda o código do jogo. Só um kit assinado pode fazer isso."));
                    return;
                }
            }
            step(2);
            PnkStore.InstalledKit now = PnkStore.installedMeta(app, id);
            PnkFeedClient.FeedEntry e = PnkFeedClient.entryFor(app, id);
            String sha = PnkStore.sha256File(f);
            ui(() -> { closeSteps(); ask(p, signed, now, e, sha); });
        }

        private void ask(PnkImporter.ProbeResult p, boolean signed, PnkStore.InstalledKit now, PnkFeedClient.FeedEntry e, String sha) {
            String sub = p.name + ", kit de montagem " + p.version;
            if (now != null && sha.equalsIgnoreCase(now.archiveSha256)) {
                drop();
                ask("check", "Você já tem este kit", sub).say("O arquivo é igual ao kit em uso. Nada foi mudado.").show("OK", null, null, null, null, null);
            } else if (!p.missing.isEmpty()) {
                PnkFeedClient.KitVersion w = e == null ? null : e.waiting();
                String app = w != null && w.version.equals(p.version) ? w.minAppVersion : null;
                boolean keep = w != null && w.version.equals(p.version);
                ask("warning", "Este kit precisa de um app mais novo", sub).say(app == null || app.isEmpty() ? "Ele usa algo que este app ainda não tem." : "Funciona com o app " + app + " ou mais novo.")
                        .note(keep ? "Guardado para depois, ele espera neste aparelho e é usado depois da atualização do app." : NOTHING)
                        .show("Atualizar o app", () -> { drop(); UpdatePage.open(a); }, keep ? "Guardar para depois" : null, () -> { drop(); KitWork.ahead(a, e.titleId, w); if (then != null) then.run(); }, "Cancelar", null);
            } else if (signed && now != null && now.tierLevel < 2 && PnkStore.compareVersions(p.version, now.version) < 0) {
                ask("kit", "Este kit é mais antigo", p.name).say("Você usa a " + now.version + ", o arquivo é a " + p.version + ".")
                        .note(now.version + " fica neste aparelho, e dá para voltar a ela nas versões.")
                        .show("Usar " + p.version, () -> put(p, false, now.version), null, null, "Cancelar", null);
            } else if (signed) {
                ask("kit", p.name, "Kit de montagem " + p.version).say("A assinatura confere.")
                        .card(true, "Kit assinado", "Conferido, e sem mudanças desde então.").show("Usar este kit", () -> put(p, false, null), null, null, "Cancelar", null);
            } else if (e != null && e.newest() != null) {
                PnkFeedClient.KitVersion v = e.newest();
                ask("kit", "Há um kit assinado", p.name + ", o seu arquivo é a " + p.version).say("O seu arquivo não é assinado. Há um kit assinado " + v.version + " para o mesmo jogo.")
                        .card(true, "Kit assinado " + v.version, "Conferido, e recebe as atualizações sozinho.")
                        .show("Pegar " + v.version, () -> signedInstead(p.name, e.titleId, v), "Usar o meu arquivo", () -> unsigned(p, "Usar o seu arquivo?", "O kit assinado é a escolha mais segura. Você pode trocar para ele quando quiser.", v.version), "Cancelar", null);
            } else unsigned(p, "Este kit não é assinado", e == null && nothingRead() ? "Não há internet, então o app não sabe se existe um kit assinado. Use o arquivo só se confiar em quem fez."
                    : "Ainda não há kit assinado para este jogo, então ninguém conferiu este arquivo. Use só se confiar em quem fez.", null);
        }

        /** Whether the feed was never read: a signed kit may be there all the same */
        private static boolean nothingRead() { return KitsUi.fetchedAt() <= 0; }

        private void unsigned(PnkImporter.ProbeResult p, String title, String say, String keepOver) {
            ask("warning", title, p.name + ", kit de montagem " + p.version).say(say).card(false, "O que ele pode fazer", KitAsk.UNSIGNED).trust()
                    .show("Usar este kit", () -> put(p, true, keepOver), null, null, "Cancelar", null);
        }

        private void signedInstead(String name, String id, PnkFeedClient.KitVersion v) {
            drop();
            KitWork.kit(a, id, v, x -> {
                if (a.isFinishing() || a.isDestroyed() || x instanceof KitWork.Stopped) return;
                if (x == null) done(name, id, v.version, false); else ask("warning", "O kit não foi baixado", name + ", kit de montagem " + v.version).say(KitWork.words(x)).show("OK", null, null, null, null, null);
                if (then != null) then.run();
            });
            KitAsk.fetching(a, "Pegando o kit assinado", name + ", kit de montagem " + v.version, "k:" + id);
        }

        /** held: the version that is not offered again now, because the player just chose this file over it */
        private void put(PnkImporter.ProbeResult p, boolean unsigned, String held) {
            File f = file;
            if (f == null) return;
            open("kit", "Colocando o kit no lugar", p.name + ", kit de montagem " + p.version, "O kit que você tem continua em uso até este ficar completo.", false, "Abrindo o kit", "Preparando os ajustes dele");
            work(() -> {
                String id = p.titleId.toUpperCase(Locale.ROOT);
                KitWork.put(app, f, p, unsigned);
                step(1);
                PnkFeedClient.hold(app, id, held);
                ui(() -> { closeSteps(); drop(); Feel.accepted(a); changed(true); done(p.name, id, p.version, unsigned); });
            });
        }

        private void done(String name, String id, String version, boolean file) {
            LibraryScanner.Title t = KitShelf.titleOf(app, id);
            String sub = "0.0.0".equals(version) ? "Kit de um .zip antigo" : "Kit de montagem " + version + (file ? ", de um arquivo" : "");
            if (t == null) {
                ask("check", "O kit espera o jogo dele", name + ", " + sub.toLowerCase(Locale.ROOT)).say(name + " ainda não está na sua biblioteca. O kit é usado quando você adicionar o jogo.").show("OK", null, null, null, null, null);
                return;
            }
            KitAsk q = ask("check", "O kit está pronto", sub).say("A próxima montagem de " + name + (file ? " usa o kit do arquivo." : " usa o kit " + version + "."));
            if (file) q.note("O app continua procurando um kit assinado e avisa quando houver. Ele nunca troca o seu arquivo sem perguntar.");
            q.show("Montar o jogo", () -> KitAsk.build(a, id), null, null, "Depois", null);
        }

        // ---- An older .zip kit, and a mod kit ----

        private void older(File f, String id) {
            String name = name(id);
            if (another(id, name)) return;
            step(2);
            PnkFeedClient.FeedEntry e = PnkFeedClient.entryFor(app, id);
            PnkFeedClient.KitVersion v = e == null ? null : e.newest();
            ui(() -> {
                closeSteps();
                KitAsk q = ask("kit", "Um arquivo de kit antigo", name);
                if (v != null) q.say("O app agora usa kits .pnk, e há um assinado para este jogo.").card(true, "Melhor: o kit assinado " + v.version, "Conferido, com as correções feitas depois.")
                        .show("Pegar " + v.version, () -> signedInstead(e.name, id, v), "Converter o arquivo antigo", () -> trust(f, name, v.version), "Cancelar", null);
                else if (nothingRead()) q.say("Não há internet, então o app não sabe se existe um kit assinado. Tente de novo ou converta este arquivo agora.")
                        .show("Tentar de novo", () -> lookAgain(f, id, name), "Converter o arquivo", () -> trust(f, name, null), "Cancelar", null);
                else q.say("Ainda não há kit assinado para este jogo. O app pode converter este arquivo para .pnk aqui no aparelho.").card(false, "Ele fica sem assinatura", KitAsk.UNSIGNED).trust()
                        .note("O seu .zip fica onde está. O app avisa quando sair um kit assinado.").show("Converter e usar", () -> convert(f, name, null), null, null, "Cancelar", null);
            });
        }

        private void lookAgain(File f, String id, String name) {
            open("folder", "Um arquivo de kit antigo", name, null, true, "Procurando um kit assinado deste jogo");
            work(() -> {
                PnkFeedClient.syncFeedManual(app, null);
                if (stopped) { drop(); return; }
                older(f, id);
            });
        }

        private void trust(File f, String name, String held) {
            ask("warning", "Converter o arquivo antigo?", name).say("O app faz um .pnk com ele aqui no aparelho. O seu .zip fica onde está.").card(false, "Ele fica sem assinatura", KitAsk.UNSIGNED).trust()
                    .show("Converter e usar", () -> convert(f, name, held), null, null, "Cancelar", null);
        }

        private void convert(File zip, String name, String held) {
            open("folder", "Convertendo o kit antigo", name, null, true, "Lendo os ajustes e as listas de shaders", "Conferindo o .pnk novo", "Colocando no lugar");
            work(() -> {
                File pnk;
                try { pnk = OldKit.toPnk(zip, PnkStore.stagingDir(app)); } finally { PnkStore.deleteQuietly(zip); }
                file = pnk;
                if (stopped) { drop(); return; }
                step(1);
                PnkImporter.ProbeResult p = new PnkImporter().probeKit(pnk);
                String id = p.titleId.toUpperCase(Locale.ROOT), why = Kits.pnkCodeProblem(app, pnk, id, p.tier.level);
                if (why != null) {
                    android.util.Log.w("peanuts", "kit file " + fileName + ": " + why);
                    ui(() -> {
                        closeSteps();
                        drop();
                        Feel.refused(a);
                        ask("warning", "Este kit antigo não pode ser usado", name).say("Ele muda o código do jogo. Só kits assinados podem fazer isso.").note("On peanuts-kits you can ask for a signed kit. " + NOTHING)
                                .show("OK", null, "Open peanuts-kits", () -> page(), null, null);
                    });
                    return;
                }
                step(2);
                KitWork.put(app, pnk, p, true);
                PnkFeedClient.hold(app, id, held);
                ui(() -> { closeSteps(); drop(); Feel.accepted(a); changed(true); done(name, id, p.version, true); });
            });
        }

        private void page() {
            try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/davdxpx/peanuts-kits"))); }
            catch (android.content.ActivityNotFoundException e) { Toasts.makeText(a, "Nenhum app deste aparelho abre páginas da internet.", Toast.LENGTH_LONG).show(); }
        }

        private void mod(File f) {
            ui(() -> {
                closeSteps();
                ask("folder", "Este é um kit de mod", fileName).say("Ele é de um mod, não do jogo. O app guarda junto com o mod.")
                        .show("Adicionar ao mod", () -> work(() -> addMod(f)), null, null, "Cancelar", null);
            });
        }

        private void addMod(File f) throws IOException {
            Kits.Taken t;
            try (InputStream in = new java.io.FileInputStream(f)) { t = Kits.importFile(app, in); }
            ui(() -> {
                closeSteps();
                drop();
                if (t.mod == null) return;
                ask("check", "O kit de mod foi adicionado", fileName).say("Versão " + t.mod.version + " agora está com o mod dele. Aparece em Mods e trapaças do jogo.").show("OK", null, null, null, null, null);
                if (then != null) then.run();
            });
        }

        // ---- A companion ----

        private void companion(File f, boolean allowOlder) throws IOException {
            CompanionFile.Info info;
            try { info = CompanionFile.read(f, fileName); }
            catch (CompanionFile.Refused e) {
                boolean damaged = CompanionFile.Refused.DAMAGED.equals(e.code);
                ui(() -> { if (damaged) pickAnother("Este arquivo está danificado", e.getMessage()); else if (CompanionFile.Refused.NEEDS_NEWER_APP.equals(e.code)) newerApp(fileName, e.getMessage()); else no("Este app de segunda tela não pode ser usado", fileName, e.getMessage()); });
                return;
            }
            String id = info.titleId.toUpperCase(Locale.ROOT);
            CompanionImport.Target t = CompanionImport.target(app, id);
            String name = t.inLibrary ? t.name : name(id);
            if (another(id, name)) return;
            step(2);
            String sha = PnkStore.sha256File(f);
            java.util.Map<String, List<CompanionPort.Item>> all = KitShelf.catalog(false);
            List<CompanionPort.Item> releases = all == null ? null : all.get(id);
            CompanionPort.Item same = null;
            if (releases != null) for (CompanionPort.Item r : releases) if (sha.equalsIgnoreCase(r.sha256)) same = r;
            CompanionPort.Item known = same;
            String newest = releases == null || releases.isEmpty() ? null : releases.get(0).version;
            ui(() -> {
                closeSteps();
                String sub = name + ", segunda tela " + info.version;
                if (known != null) ask("companion", name, "Segunda tela " + info.version).say("O arquivo é igual ao do catálogo.").card(true, "Conferido", "Todas as partes batem com a conferência do catálogo.")
                        .show("Instalar", () -> install(f, name, info.version, newest, false, known), null, null, "Cancelar", null);
                else ask("warning", "Este app de segunda tela não foi conferido", sub).say("O catálogo não tem este arquivo. Ele roda como parte do app, então instale só se confiar em quem fez.").trust()
                        .show("Instalar", () -> install(f, name, info.version, newest, false, null), null, null, "Cancelar", null);
            });
        }

        private void newerApp(String sub, String say) {
            closeSteps();
            drop();
            Feel.refused(a);
            ask("warning", "Este app de segunda tela precisa de um app mais novo", sub).say(say).note(NOTHING).show("Atualizar o app", () -> UpdatePage.open(a), null, null, "Cancelar", null);
        }

        /** A running game keeps its companion's files open: installed as soon as it is closed */
        private void waitForGame(Runnable then) {
            ask("warning", "Primeiro feche o jogo", fileName).say("Um jogo está aberto. O app da segunda tela pode mudar quando você fechar.").show("Instalar quando fechar", () -> {
                open("companion", "Primeiro feche o jogo", fileName, "Deixe o app aberto até lá.", true, "Esperando o jogo fechar");
                work(() -> {
                    while (!stopped && dev.peanuts.companion.Installer.gameRunning(app)) try { Thread.sleep(1000); } catch (InterruptedException e) { stopped = true; }
                    if (stopped) drop(); else ui(then);
                });
            }, null, null, "Cancelar", null);
        }

        private void install(File f, String name, String version, String newest, boolean older, CompanionPort.Item known) {
            if (dev.peanuts.companion.Installer.gameRunning(app)) { waitForGame(() -> install(f, name, version, newest, older, known)); return; }
            open("companion", "Instalando o app da segunda tela", name + ", segunda tela " + version, "O app de segunda tela que você tem fica até este estar completo.", false, "Conferindo cada parte", "Colocando junto do jogo");
            work(() -> {
                CompanionImport.Done d;
                if (known != null) {   // the catalog's own release: installed as the catalog does, so it counts as checked and gets its updates
                    CompanionImport.Target t = CompanionImport.target(app, known.titleId);
                    CompanionPort.install(known, t.root, app.getCacheDir(), (what, n, total) -> { if ("extract".equals(what)) step(1); }, null, app);
                    ui(() -> installed(name, version, true, t));
                    return;
                }
                try { d = CompanionImport.install(app, f, fileName, wanted, older, (what, n, total) -> { if (!"verify".equals(what)) step(1); }); }
                catch (CompanionFile.Refused e) {
                    ui(() -> {
                        if (CompanionFile.Refused.OLDER.equals(e.code)) {
                            closeSteps();
                            ask("companion", "Este app de segunda tela é mais antigo", name).say(e.getMessage()).note("O que você tem fica neste aparelho, e dá para voltar a ele nas versões.")
                                    .show("Instalar " + version, () -> install(f, name, version, newest, true, known), null, null, "Cancelar", null);
                        } else if (CompanionFile.Refused.NEEDS_NEWER_APP.equals(e.code)) newerApp(name + ", segunda tela " + version, e.getMessage());
                        else no("Este app de segunda tela não pode ser usado", name + ", segunda tela " + version, e.getMessage());
                    });
                    return;
                }
                if (newest != null) PeanutsPrefs.companionKept(app, d.info.titleId.toUpperCase(Locale.ROOT), newest);   // the player just chose the file over it
                ui(() -> installed(name, version, d.result.changed(), d.target));
            });
        }

        private void installed(String name, String version, boolean changed, CompanionImport.Target t) {
            closeSteps();
            drop();
            Feel.accepted(a);
            changed(false);
            ask("check", !changed ? "Você já tem este app de segunda tela" : t.inLibrary && t.built ? "O app da segunda tela está instalado" : "O app da segunda tela espera o jogo dele", name + ", segunda tela " + version)
                    .say(!changed ? "Nada foi mudado." : !t.inLibrary ? "Esse jogo ainda não está na sua biblioteca. O app da segunda tela aparece depois de adicionar e montar."
                            : !t.built ? name + " ainda não foi montado. O app da segunda tela aparece depois de montar o jogo." : "Aparece na segunda tela na próxima abertura do jogo.")
                    .show("OK", null, null, null, null, null);
        }
    }
}
