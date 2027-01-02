package dev.peanuts.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import dev.peanuts.app.R;
import dev.peanuts.PeanutsPrefs;
import dev.peanuts.build.BuildHistory;
import dev.peanuts.build.BuildPipeline;
import dev.peanuts.build.BuildQueue;
import dev.peanuts.build.BuildTime;
import dev.peanuts.build.BuiltWith;
import dev.peanuts.build.FileChoice;
import dev.peanuts.build.PackNote;
import dev.peanuts.build.Reimport;
import dev.peanuts.build.SpaceEstimate;
import dev.peanuts.build.UpdateFound;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A game's build: the Build area of its page (GamePage, GameAreas.BUILD). It was a dialog of up to ten rows; now it is an area of the page, so every choice
 * has room and the page's own Back, focus and second screen. What it shows, top to bottom:
 * <ul>
 * <li>what happens now: the build of this game with its step, percent and time left (Stop, Open Builds), its place in the queue (Remove from queue), or
 *     how its last build stopped and what helps (BuildsPage.stopActions);</li>
 * <li>what is needed first (keys and firmware: a one-time setup, owner 2026-11-13), and for a built game what changed since (an update found beside its
 *     .nup, shaders of an earlier app version) with Rebuild;</li>
 * <li>the game files as cards: the base, the update that goes in (the newest found; Choose another has every one found, No update, and a file) with whether
 *     this app version knows it, and the DLC (the ones matched by title ID, each can be left out; a file picked adds more). A file can hold the game, its
 *     update and its DLC: what goes in is the choice's, not the files' (dev.peanuts.build.FileChoice, issue #867);</li>
 * <li>where and how: the build destination, the space needed against the space free there, the companion and its switch, and the time this device took
 *     for builds like it (BuildTime);</li>
 * <li>the quiet ways, each with its reason: Build anyway (an untested version, asked first), Import again (a .nup made anew from the dumps), Import pack.</li>
 * </ul>
 * The page's one yellow button starts the build of a game without one (primary: Build, or Add to queue with its place; the panel's button where Play sits,
 * a phone's bar at the bottom). Build hands the area's {@link State} to the pipeline through {@link Library#startBuild}. The second screen explains the card
 * or row the focus is on ({@link #explain}). The statics are what a build without the page uses (Build all, Resume, Try anyway, the control interface).
 * <p>
 * A game whose base is a .nup also gets Import again ({@link #importAgain}): Build and Rebuild use the .nup that is there, so this is the one way to make it
 * anew from the dumps, with the update and DLC found now (dev.peanuts.build.Reimport says what it needs and asks first). A pack that was built without some
 * shaders because the DLC was not imported says so on the DLC card (dev.peanuts.build.PackNote).
 */
public final class GameSheet {
    static final int REQ_UPDATE = LibrarySettings.REQ_SHEET_UPDATE, REQ_DLC = LibrarySettings.REQ_SHEET_DLC;

    /** What the pipeline gets: the files to import, where the .nup and the pack go, the companion to install. Public: dev.peanuts.build reads it */
    public static final class State {
        public String titleId, name;
        /** The base: a dump folder, a .nup or an NSP/XCI (then needsImport) */
        public File base; public boolean needsImport, plainNsp; public long baseVersion;
        /** The update file to import with the base (null: none), its version; and the DLC files */
        public File update; public long updateVersion;
        public final List<File> dlcs = new ArrayList<>();
        /** What goes in from these files: which update, and which DLC stay out */
        public FileChoice take = FileChoice.ALL;
        /** The folder of the game: the dump folder, the .nup's folder, or <game folder>/<name>, where the import writes nup (home/<home name>.nup) */
        public File home, nup;
        /** What upstream starts (the dump or the .nup), null before the import makes it */
        public File launch;
        /** The companion to install into companionRoot after the build (null: none), the catalog entry's package name and version */
        public String companionPackage, companionVersion; public boolean installCompanion; public File companionRoot;
        /** The catalog item (CompanionPort.Item), for the installer */
        public Object companionItem;
        /** The player's explicit "Build anyway" for a version not in the profile's build list (P1), or "Try anyway" on a build card that asked: never set on its own */
        public boolean buildAnyway;
        /** Import again: the .nup to make anew from base/update/dlcs (null: an ordinary build), and its second choice, the old file deleted first */
        public File replaceNup; public boolean deleteOldFirst;
    }

    /** The Build area that shows (the file pickers' results go to it: LibrarySettings.result), null when none does */
    static GameSheet current;

    private final Activity a;
    final String titleId, name;
    private final LibraryScanner.Title title;   // null: a listed game the scan does not know (a .nup picked from elsewhere)
    private final CompanionPort.Item companion;
    private LibraryScanner.Source chosenUpdate;
    private File probing;   // an update file picked outside the scanned folders, read off the main thread (picked); Build waits for it
    private int probingDlc;   // picked DLC files currently being read off the main thread; Build waits for them
    private final List<File> extraDlc = new ArrayList<>();
    private boolean installCompanion;
    private LinearLayout box;          // the area's body while it shows
    private Runnable again;            // the page again (GamePage's facts.again): a choice changed what the area and the panel show
    private final Map<View, Runnable> explains = new HashMap<>();   // a card or row of the area, and its explanation on the second screen
    private Runnable observer;
    private String shownState;         // what happens now, as the area was drawn (a change draws the page again)
    private TextView liveStep, livePct, liveLeft, liveOf;
    private ProgressBar liveBar;
    private Fogo liveFogo;
    private View liveGoOn;

    private GameSheet(Activity a, String titleId, String name) {
        this.a = a;
        this.titleId = titleId;
        this.title = titleOf(titleId);
        this.name = title != null && !title.name.isEmpty() ? title.name : name;
        this.companion = CompanionPort.forTitle(Library.catalogNow(), titleId);
        if (title != null) chosenUpdate = chosenOf(a, title);
        if (title == null || title.base == null || !title.base.plainNsp) {
            for (String d : PeanutsPrefs.chosenDlc(a, titleId)) extraDlc.add(new File(d));
        }
        installCompanion = companion != null && PeanutsPrefs.installCompanion(a, titleId);
    }

    /** The build of a game for its page (GamePagePort makes it once a page): its scanned files, and its choices as they were stored */
    public static GameSheet forPage(Activity a, String titleId, String name) { return new GameSheet(a, titleId, name); }

    /** The game's page at its Build area (a cover's tap, Update shaders, a stopped build's Open the game page; MainActivity's and Ondevice's old sheet calls) */
    public static void open(Activity a, String titleId) { dev.peanuts.app.GamePagePort.openBuild(a, titleId); }

    /** The scan's title of a game, null when the scan does not know it */
    static LibraryScanner.Title titleOf(String titleId) {
        if (titleId == null) return null;
        for (LibraryScanner.Title t : Library.titlesNow()) if (t.titleId.equalsIgnoreCase(titleId)) return t;
        return null;
    }

    /** Whether the scan knows the game (its page then has a Build area with its files) */
    boolean scanned() { return title != null; }

    /** The scan says this game is not supported (a page of the Build area's sentence only) */
    boolean unknown() { return title != null && title.status == LibraryScanner.Status.NO_PROFILE; }

    /** Um jogo sem receita que a função adicionada pela pessoa abre: só os arquivos de jogo, como vieram do console */
    private boolean reserva() { return app.forja.tela.Funcoes.ligada() != null && ForjaMontar.original(title) != null; }
    /** Montar, Emular ou os dois, para um jogo que ainda não está montado (app.forja.core.MontarOuEmular) */
    private app.forja.core.MontarOuEmular escolha() {
        return app.forja.core.MontarOuEmular.de(!unknown(), chosenVersionState() != LibraryScanner.VersionState.UNSUPPORTED, ForjaMontar.original(title) != null,
                title.status == LibraryScanner.Status.READY, ForjaMontar.recusou(a, title, lastStop(), chosenUpdate), false);
    }
    /** Por que a página só oferece Emular */
    private String soEmular(app.forja.core.MontarOuEmular.Porque p) {
        boolean tem = app.forja.tela.Funcoes.ligada() != null;
        String s = p == app.forja.core.MontarOuEmular.Porque.SEM_RECEITA ? "Ainda não há receita para montar este jogo"
                : p == app.forja.core.MontarOuEmular.Porque.VERSAO ? "Sem receita para a versão " + versionWords(ForjaMontar.versao(title, chosenUpdate)) + "." + (title.recommendedVersion >= 0 && title.supportedBuilds.containsKey(title.recommendedVersion) ? " O app monta a " + versionWords(title.recommendedVersion) : "")
                : "A montagem não aceitou estes arquivos. Com outra versão ou mais arquivos, o Montar volta";
        return tem ? s : s + (s.endsWith(".") ? "" : ".") + " Falta o emulador: Emular mostra como adicionar";
    }
    private void emula() {
        if (app.forja.tela.Funcoes.ligada() == null) { a.startActivity(new android.content.Intent(a, app.forja.tela.PaginaFuncoes.class)); return; }
        app.forja.tela.Funcoes.joga(a, titleId, title.name, ForjaMontar.original(title), arquivos(title.updates), arquivos(title.dlcs));
    }
    private Primary soEmular(app.forja.core.MontarOuEmular e) {
        Primary p = new Primary();
        p.label = "Emular"; p.line = soEmular(e.porque); p.icon = R.drawable.ic_play; p.run = this::emula;
        return p;
    }
    /** O segundo botão, ao lado do amarelo */
    private Primary comEmular(Primary p) {
        if (ForjaMontar.original(title) == null) return p;
        p.outra = new Primary(); p.outra.label = "Emular"; p.outra.icon = R.drawable.ic_play; p.outra.run = this::emula;
        return p;
    }

    /** O Montar ao lado do Jogar de um jogo montado que ganhou arquivos depois (null: não ganhou). O que está montado abre até a montagem nova ficar pronta */
    Primary novaMontagem() {
        if (title == null || title.status != LibraryScanner.Status.READY || title.base == null) return null;
        Library lib = Library.now();
        if (lib == null || lib.building(titleId) || Library.queued(titleId) != null || blocked() != null || !PeanutsPrefs.hasKeys(a) || !PeanutsPrefs.hasFonts(a)) return null;
        UpdateFound.Found f = found();
        java.util.Set<String> novos = ForjaMontar.novos(a, title);
        if (f == null && novos.isEmpty()) return null;
        boolean soMods = f == null;
        for (String x : novos) if (!x.contains("/")) soMods = false;
        Primary p = new Primary();
        p.label = BuildPipeline.queueing() ? "Pôr na fila" : "Montar";
        p.line = f != null ? UpdateFound.what(f, updateName(f)) + ". Jogar abre a montagem atual"
                : soMods ? "Há mod ou tradução nova. Ela já entra ao abrir; monte de novo se não aparecer" : "Há arquivos novos deste jogo. Jogar abre a montagem atual";
        p.run = f != null ? () -> importAgain(a, Library.now(), title, companion, this::refresh, f, false) : this::startBuild;
        return p;
    }
    private static List<File> arquivos(List<LibraryScanner.Source> l) { List<File> r = new ArrayList<>(); for (LibraryScanner.Source s : l) r.add(s.file); return r; }

    // ---- The tile and the page's one button ----

    /** The Build tile's line: what happens now, else what was found or how it is built */
    CharSequence tileLine() {
        if (title == null) return "Montar de novo, importando outra vez";
        if (unknown()) {
            dev.peanuts.build.PnkFeedClient.FeedEntry fe = KitsUi.cachedEntry(titleId);
            if (KitsUi.pnkCanDownload(fe)) return "Kit disponível";
            if (fe != null && !fe.compatible) return KitsUi.pnkImpactBadge(fe);
            return reserva() ? "Só Emular: ainda não há receita" : a.getString(R.string.not_supported_yet);
        }
        Library lib = Library.now();
        if (lib != null && lib.building(titleId)) {
            BuildSteps.Now n = BuildSteps.now(a);
            return n != null && !n.mods ? "Building, " + n.percent + " %" : "Montando";
        }
        BuildQueue.Item q = Library.queued(titleId);
        if (q != null) return queuedWords(q);
        BuildHistory.Record stop = lastStop();
        if (stop != null) return BuildSteps.shortCause(stop.code);
        if (title.status == LibraryScanner.Status.READY) {
            UpdateFound.Found f = found();
            return f != null ? UpdateFound.what(f, updateName(f)) : dev.peanuts.build.PnkStore.changedSince(a, titleId, title.packDir) ? "Falta montar" : "Montado";
        }
        return foundLine();
    }

    /** "Not built yet. Update 1.0.3 and 1 DLC found." */
    private String foundLine() {
        List<String> items = new ArrayList<>();
        if (chosenUpdate != null) items.add("update " + versionWords(chosenUpdate.version));
        int n = dlcIn();
        if (n > 0) items.add(n == 1 ? "1 DLC" : n + " DLC");
        if (items.isEmpty()) return "Ainda não montado";
        String s = String.join(" e ", items);
        return "Ainda não montado. " + Character.toUpperCase(s.charAt(0)) + s.substring(1) + " encontrado(s).";
    }

    /** The DLC that go in: the ones found and not left out, and the ones added here */
    private int dlcIn() {
        FileChoice c = choice(a, title);
        int n = extraCount();
        for (LibraryScanner.Source d : dlcs()) if (c.dlc(d.titleId)) n++;
        return n;
    }

    private int extraCount() {
        int n = 0;
        for (File f : extraDlc) { boolean known = false; for (LibraryScanner.Source d : title.dlcs) if (d.file.equals(f)) known = true; if (!known) n++; }
        return n;
    }

    /** The page's yellow button for a game without a build: what it says, the line under it, whether it is on, and what it does */
    static final class Primary {
        String label, line;
        int icon = R.drawable.ic_build;
        boolean enabled = true;
        Runnable run;
        /** Forja: o segundo botão, ao lado deste (null: nenhum) */
        Primary outra;
    }

    /** The yellow button of a game without a build (null: the page has none, as for a built game, whose button is Play, or one that builds now) */
    Primary primary() {
        if (title == null) return null;
        if (unknown()) {
            dev.peanuts.build.PnkFeedClient.FeedEntry fe = KitsUi.cachedEntry(titleId);
            Primary p = new Primary();
            if (KitsUi.pnkCanDownload(fe)) {
                p.label = "Montar";   // Forja: a receita deste jogo não vem no app, e o primeiro toque a baixa
                p.line = "Primeiro baixa a receita deste jogo. " + KitsUi.pnkImpactDetail(fe);
                p.icon = R.drawable.ic_build;
                p.run = () -> KitsUi.downloadPnkUpdate(a, fe, this::afterPnkImported);
                return comEmular(p);
            }
            if (escolha().emular) return soEmular(escolha());
            p.label = "Importar kit .pnk";
            p.line = "Adicione suporte a este jogo com um arquivo de kit .pnk";
            p.icon = R.drawable.ic_build;
            p.run = () -> KitImportUi.pickPnk(a, titleId, this::afterPnkImported);
            return p;
        }
        if (title.status == LibraryScanner.Status.READY) return null;
        Library lib = Library.now();
        if (lib == null || lib.building(titleId)) return null;
        Primary p = new Primary();
        boolean needKeys = !PeanutsPrefs.hasKeys(a), needFonts = !PeanutsPrefs.hasFonts(a);
        if (needKeys) { p.label = "Adicionar chaves"; p.line = needFonts ? "Depois o firmware, depois Montar" : "Só é preciso uma vez, antes da primeira montagem"; p.run = () -> LibrarySettings.pickKeys(a); return p; }
        if (needFonts) { p.label = "Escolher firmware"; p.line = "Só é preciso uma vez, antes da primeira montagem"; p.run = () -> LibrarySettings.pickFirmwareSource(a); return p; }
        BuildQueue.Item q = Library.queued(titleId);
        boolean lendo = probing != null || probingDlc > 0 || fileGone() || title.home == null;
        app.forja.core.MontarOuEmular e = lendo || q != null ? null : escolha();
        if (e != null && !e.montar) return soEmular(e);
        boolean toQueue = q != null || BuildPipeline.queueing();
        p.label = toQueue ? "Pôr na fila" : "Montar";
        p.run = this::startBuild;
        String why = blocked();
        if (why != null) { p.enabled = false; p.line = why; return p; }
        if (q != null) {
            String place = BuildPipeline.queueNow() == null ? "" : BuildPipeline.queueNow().placeText(q);
            p.line = "Mantém o lugar" + (place.isEmpty() ? "" : ", " + place) + ", com os arquivos escolhidos aqui";
        } else {
            String forAll = nupForPrograms();
            p.line = toQueue ? queueLine() : differs(a, title) ? "Importa os arquivos do jogo de novo antes" : isDirectBuild() ? "Lê os seus arquivos NSP/XCI direto, sem fazer cópia .nup"
                    : forAll != null ? "Um .nup para todos os jogos dele antes, " + forAll : estimate().words();
        }
        if (e != null && e.emular) { comEmular(p); p.line += (p.line.endsWith(".") ? "" : ".") + " Montar e Emular têm cada um o seu save"; }
        return p;
    }

    /** Why Build cannot start, in a few words, null when it can */
    private String blocked() {
        if (title.base == null) return "Nenhum jogo base encontrado";
        if (probing != null) return "Lendo a atualização que você escolheu";
        if (probingDlc > 0) return "Lendo a DLC que você escolheu";
        if (!directMissing().isEmpty()) return "Primeiro ponha de volta o arquivo NSP/XCI que falta";
        if (fileGone()) return "Primeiro escolha o arquivo de novo";
        if (title.home == null) return "Primeiro adicione uma pasta de jogos em Ajustes › Biblioteca";
        if (chosenVersionState() == LibraryScanner.VersionState.UNSUPPORTED) return "Versão do jogo não testada";
        return null;
    }

    private boolean fileGone() {
        return title.base != null && !title.base.file.exists() || chosenUpdate != null && !chosenUpdate.file.exists() || !directMissing().isEmpty();
    }

    // ---- Direct NSP/XCI (Settings › Library › Space › Load NSP / XCI directly; dev.peanuts.build.NspDirect, BuildService.stepImport) ----

    private List<File> directFor;      // the files canDirect last read (it reads their headers), and what it said: once per set of files a page
    private boolean directCan;

    /** A direct game's original NSP/XCI files that are no longer where they were (empty for any other base) */
    private List<File> directMissing() {
        LibraryScanner.Source b = title == null ? null : title.base;
        return b != null && b.isDirect() && b.file.exists() ? dev.peanuts.build.NspDirect.missingFiles(b.file) : java.util.Collections.<File>emptyList();
    }

    /** A direct game's folder as it was written (nsp-direct.tsv), null when it cannot be read */
    private dev.peanuts.build.NspDirect.Manifest directManifest() {
        try { return dev.peanuts.build.NspDirect.read(title.base.file); } catch (java.io.IOException e) { return null; }
    }

    /** The files a build of the choices as they are now reads, as BuildService.stepImport puts them together (a direct game: its folder's files where none is chosen) */
    private List<File> buildFiles(State s) {
        java.util.LinkedHashSet<File> in = new java.util.LinkedHashSet<>();
        if (title.base != null && title.base.isDirect()) {
            dev.peanuts.build.NspDirect.Manifest m = directManifest();
            if (m == null) return new ArrayList<>();
            in.add(m.base);
            if (s.update != null) in.add(s.update);
            else if (m.update != null && m.update.isFile()) in.add(m.update);
            if (!s.dlcs.isEmpty()) { for (File d : s.dlcs) if (d.isFile()) in.add(d); }
            else for (dev.peanuts.build.NspDirect.Aoc x : m.aoc.values()) if (x.file.isFile()) in.add(x.file);
        } else if (s.base != null) {
            in.add(s.base);
            if (s.update != null) in.add(s.update);
            in.addAll(s.dlcs);
        }
        return new ArrayList<>(in);
    }

    /**
     * Whether direct NSP/XCI (the newest update and every DLC in its files) gives what is chosen here, as FileChoice.asAll says in the build: none of its
     * files holds an update newer than the one chosen (any, when none is chosen) or DLC left out. Else the build imports a .nup that honours the choice
     */
    private boolean directChoiceOk() {
        State s = state();
        if (s.take.all()) return true;
        List<File> in = buildFiles(s);
        long cap = s.take.update == FileChoice.ANY ? Long.MAX_VALUE : s.take.update;
        for (LibraryScanner.Source u : title.updates) if (u.needsImport() && in.contains(u.file) && u.version > cap) return false;
        for (LibraryScanner.Source d : title.dlcs) if (d.needsImport() && in.contains(d.file) && !s.take.dlc(d.titleId)) return false;
        if (title.base != null && title.base.isDirect()) {
            dev.peanuts.build.NspDirect.Manifest m = directManifest();
            if (m == null) return false;
            if (s.update == null && s.take.update == FileChoice.NONE && m.update != null && in.contains(m.update)) return false;
            for (dev.peanuts.build.NspDirect.Aoc x : m.aoc.values()) if (in.contains(x.file) && !s.take.dlc(x.titleId)) return false;
        }
        return true;
    }

    /**
     * #2603: with the direct setting on, a game that holds other programs this app runs (BuildPipeline.otherPrograms) is made into one .nup for all of them
     * (BuildService.directTakes). The .nup's size in words ("about 20 GB", its files' size), null for any other game
     */
    private String nupForPrograms() {
        if (title == null || !PeanutsPrefs.directNsp(a) || title.base == null || !(title.base.needsImport() || title.base.isDirect())) return null;
        if (BuildPipeline.otherPrograms(title.titleId).isEmpty()) return null;
        long bytes = 0;
        for (File f : new java.util.HashSet<>(buildFiles(state()))) if (f != null) bytes += f.length();
        return "about " + Reimport.size(bytes);
    }

    /** Whether Build reads this game's NSP/XCI files directly (the setting on, uncompressed files, a choice direct gives) instead of importing a .nup */
    private boolean isDirectBuild() {
        if (title == null || !PeanutsPrefs.directNsp(a) || title.base == null || !title.base.needsImport() || !directChoiceOk() || nupForPrograms() != null) return false;
        List<File> in = buildFiles(state());
        if (!in.equals(directFor)) { directFor = in; directCan = dev.peanuts.build.NspDirect.canDirect(in); }
        return directCan;
    }

    /** The original base file's name of a direct game (its folder's name when nsp-direct.tsv cannot be read) */
    private String directBaseName(LibraryScanner.Source b) {
        dev.peanuts.build.NspDirect.Manifest m = directManifest();
        return m != null && m.base != null ? m.base.getName() : b.file.getName();
    }

    /** "Builds 3rd, after Super Mario Odyssey and Tomodachi Life" */
    private String queueLine() {
        List<String> before = new ArrayList<>();
        BuildQueue q = BuildPipeline.queueNow();
        if (q != null) {
            BuildQueue.Item r = q.running();
            if (r != null) before.add(r.name());
            for (BuildQueue.Item w : q.waiting()) before.add(w.name());
        }
        int place = before.size() + 1;
        String after = before.isEmpty() ? "" : before.size() <= 2 ? ", depois de " + String.join(" e ", before) : ", depois de " + before.size() + " outros jogos";
        return "Monta " + ordinal(place) + after;
    }

    private static String ordinal(int n) {
        int t = n % 100, o = n % 10;
        return n + (t >= 11 && t <= 13 ? "th" : o == 1 ? "st" : o == 2 ? "nd" : o == 3 ? "rd" : "th");
    }

    private static String queuedWords(BuildQueue.Item i) {
        BuildQueue q = BuildPipeline.queueNow();
        String p = q == null ? "" : q.placeText(i);
        return p.isEmpty() ? "Na fila" : "Na fila, " + p;
    }

    /** The game's last build, when it stopped (a build with mods is Mods &amp; Cheats'), null otherwise */
    private BuildHistory.Record lastStop() {
        BuildHistory h = BuildPipeline.history(a);
        BuildHistory.Record r = h == null ? null : h.last(titleId);
        return r != null && r.stopped() && !r.mods ? r : null;
    }

    /** How long this build takes here, by its files as they are chosen now */
    private BuildTime.Estimate estimate() {
        State s = state();
        long bytes = 0;
        if (s.needsImport) {
            java.util.Set<File> in = new java.util.HashSet<>(s.dlcs);   // each file once: one can hold the game, its update and its DLC
            in.add(s.base);
            in.add(s.update);
            for (File f : in) if (f != null) bytes += f.length();
        }
        return BuildSteps.estimate(a, titleId, bytes, s.installCompanion);
    }

    // ---- The area ----

    /** The Build area into the page's body (GamePage.areaPage); again draws the page again after a choice */
    void area(LinearLayout body, Runnable again) {
        current = this;
        box = body;
        this.again = again;
        render();
        watch();
        if (toTop) {   // a build that started: its progress at the top of the area
            toTop = false;
            body.post(() -> { for (android.view.ViewParent p = body.getParent(); p != null; p = p.getParent()) if (p instanceof android.widget.ScrollView) { ((android.widget.ScrollView) p).smoothScrollTo(0, 0); break; } });
        }
    }

    private static boolean toTop;

    /** The page again: the area, its tile and the panel's button follow a choice or a build that started, ended or moved */
    private void refresh() {
        if (again != null && box != null && box.isAttachedToWindow()) again.run();
    }

    /** What happens now, in a word: a change draws the page again (the live card's numbers change in place) */
    private String stateNow() {
        Library lib = Library.now();
        if (lib != null && lib.building(titleId)) return "building";
        BuildQueue.Item q = Library.queued(titleId);
        if (q != null) return "queued " + queuedWords(q);
        BuildHistory.Record r = lastStop();
        if (r != null) return "parou " + r.ended;
        return title == null ? "" : String.valueOf(title.status);
    }

    private void watch() {
        if (observer != null) BuildPipeline.unobserve(observer);
        shownState = stateNow();
        observer = new Runnable() {
            @Override public void run() {
                if (current != GameSheet.this || box == null || !box.isAttachedToWindow()) { BuildPipeline.unobserve(this); return; }
                if (!stateNow().equals(shownState)) { BuildPipeline.unobserve(this); refresh(); return; }
                updateLive();
            }
        };
        BuildPipeline.observe(observer);
    }

    private void render() {
        box.removeAllViews();
        explains.clear();
        liveStep = livePct = liveLeft = liveOf = null;
        liveBar = null;
        liveGoOn = null;
        try { rows(); } finally { Haptics.watch(box); }
    }

    private void rows() {
        if (title == null) {
            PUi.add(box, info("Estes arquivos não estão nas suas pastas de jogos, por isso o app não consegue mostrar todos aqui. Adicione a pasta deles em "
                    + "Ajustes › Biblioteca › Pastas para montar o jogo de novo por esta página."), 4);   // a dump's Prepare again, when it has one, is upstream's row below
            return;
        }
        if (unknown()) {
            PUi.add(box, info(Upstream.profileMissing(title.titleId, title.name)), 4);
            LinearLayout c = card();
            c.addView(PUi.heading(a, "Importar um kit .pnk"));
            PUi.add(c, PUi.body(a, "Adicione suporte a este jogo com um arquivo de kit .pnk, sem atualizar nem reiniciar o app."), 6);
            Button importBtn = PUi.button(a, "Importar kit .pnk", PUi.Kind.TONAL,
                    Haptics.on(Haptics.Word.TICK, v -> KitImportUi.pickPnk(a, titleId, this::afterPnkImported)));
            PUi.add(c, importBtn, 12, PUi.wrap());
            PUi.add(box, c, 12);
            explain(c, () -> show(start("pnk", "build", "Importar um kit .pnk",
                    "Adicione suporte a este jogo com um arquivo de kit .pnk, sem atualizar nem reiniciar o app.", null),
                    keys(new String[] {"A", "Importar kit .pnk"}, new String[] {"B", "Voltar"})));
            dev.peanuts.build.PnkFeedClient.FeedEntry before = KitsUi.cachedEntry(titleId);
            KitsUi.refreshFeedEntryAsync(a, titleId, entry -> {
                if (box != null && box.isAttachedToWindow() && current == this && feedEntryChanged(before, entry)) {
                    box.post(() -> {
                        if (box != null && box.isAttachedToWindow() && current == this) afterPnkImported();
                    });
                }
            });
            return;
        }
        Library lib = Library.now();
        boolean building = lib != null && lib.building(titleId);
        BuildQueue.Item queued = building ? null : Library.queued(titleId);
        boolean ready = title.status == LibraryScanner.Status.READY;
        boolean nupBase = title.base != null && title.base.isNup();
        // what happens now
        if (building) live();
        else if (queued != null) queuedCard(queued);
        else { BuildHistory.Record stop = lastStop(); if (stop != null && !kitCame(stop)) stopCard(stop); }
        // what is needed first
        boolean needKeys = !PeanutsPrefs.hasKeys(a), needFonts = !PeanutsPrefs.hasFonts(a);
        if (!building && (needKeys || needFonts)) setup(needKeys, needFonts);
        if (title.base == null) PUi.add(box, info("Nenhum jogo base encontrado. A pasta só tem atualização ou DLC."), gap());
        // Forja: o que falta, o que fica depois de montar, e se o original já pode sair
        if (!building && queued == null && title.base != null) {
            if (!title.base.file.exists() || !directMissing().isEmpty()) ForjaMontado.sumiu(a, box, gap(), title, directMissing(), () -> { Library.removeEntry(a, title.base.file.getPath()); a.finish(); });
            else if (ready) ForjaMontado.pronto(a, box, gap(), title, this::refresh, this::startBuild);
            else if (title.base.needsImport()) ForjaMontado.escolha(a, box, gap(), !PeanutsPrefs.directNsp(a) || isDirectBuild() ? null : "Este arquivo não pode ser lido direto: é compactado, tem outros jogos dentro, ou a atualização e a DLC escolhidas pedem a cópia. O app vai fazer a cópia montada.", this::refresh);
        }
        // a built game: what changed since
        if (ready && !building) {
            UpdateFound.Found f = found();
            if (f != null) foundCard(f);
            rebuild();
        }
        // the game files
        long[] without = nupBase ? PackNote.without(title.packDir) : null;
        files(without, building);
        // what builds the game and what shows beside it
        kitAndCompanion(building);
        // where and how
        whereAndHow(building);
        // the quiet ways
        quiet(building, title.base != null && title.base.canReimport());
    }

    private int gap() { return box.getChildCount() == 0 ? 4 : 12; }

    /** A line in a soft card: a sentence the area says */
    private View info(CharSequence s) {
        LinearLayout c = PUi.inner(a, R.color.pn_card);
        c.setPadding(PUi.dp(a, 14), PUi.dp(a, 12), PUi.dp(a, 14), PUi.dp(a, 12));
        c.addView(PUi.body(a, s));
        return c;
    }

    private LinearLayout card() {
        LinearLayout c = PUi.card(a);
        int p = PUi.dp(a, 14);
        c.setPadding(p, p, p, p);
        return c;
    }

    private void section(String label) { PUi.add(box, PUi.section(a, label), box.getChildCount() == 0 ? 4 : 18); }

    // ---- What happens now ----

    /** This game builds: its step, its percent, the time left, Stop and Open Builds; Go on anyway in a heat pause (#803) */
    private void live() {
        LinearLayout c = card();
        LinearLayout top = PUi.row(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        liveStep = PUi.text(a, "Iniciando", 16, R.color.pn_text, 700);
        top.addView(liveStep, PUi.weight());
        livePct = PUi.text(a, "", 16, R.color.pn_accent, 700);
        top.addView(livePct, PUi.wrap());
        c.addView(top);
        liveFogo = new Fogo(a);   // Forja: o fogo cresce com a montagem
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(PUi.dp(a, 112), PUi.dp(a, 112));
        fp.gravity = Gravity.CENTER_HORIZONTAL;
        PUi.add(c, liveFogo, 8, fp);
        liveBar = Strip.card(a);
        liveBar.setMax(100);
        PUi.add(c, liveBar, 10);
        LinearLayout under = PUi.row(a);
        liveOf = PUi.small(a, "");
        under.addView(liveOf, PUi.weight());
        liveLeft = PUi.small(a, "");
        under.addView(liveLeft, PUi.wrap());
        PUi.add(c, under, 6);
        PUi.add(c, PUi.small(a, "Continua com a tela apagada e mesmo se você sair do app."), 6);
        Button stop = PUi.button(a, "Parar", PUi.Kind.TONAL, v -> stopAsk());
        Button open = PUi.button(a, "Abrir Montagens", PUi.Kind.QUIET, Haptics.on(Haptics.Word.CLICK, v -> BuildsPage.open(a, titleId)));
        LinearLayout buttons = PUi.row(a);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        buttons.addView(stop, PUi.wrap());
        LinearLayout.LayoutParams ol = PUi.wrap();
        ol.setMarginStart(PUi.dp(a, 12));
        buttons.addView(open, ol);
        PUi.add(c, buttons, 12);
        Button goOn = PUi.button(a, "Continuar assim mesmo", PUi.Kind.TONAL, v -> { Haptics.play(v, Haptics.Word.HEAVY); BuildPipeline.goOnAnyway(a); v.setVisibility(View.GONE); });
        goOn.setVisibility(View.GONE);
        liveGoOn = goOn;
        PUi.add(c, goOn, 10, PUi.wrap());
        PUi.add(box, c, gap());
        explain(c, () -> explainLive());
        updateLive();
    }

    private void updateLive() {
        if (liveStep == null) return;
        BuildSteps.Now n = BuildSteps.now(a);
        if (n == null || n.mods || !titleId.equalsIgnoreCase(n.titleId)) return;
        String step = n.stage >= 0 ? BuildSteps.NAMES[n.stage] : "Iniciando";
        String wait = BuildPipeline.goOnOffered(titleId) ? "Em pausa: o aparelho está quente demais" : null;
        liveStep.setText(wait != null ? wait : step);
        livePct.setText(n.percent + " %");
        Motion.progress(liveBar, Math.max(0, Math.min(100, n.percent)), false);
        liveFogo.andamento(n.percent, false);
        int total = 0, at = 0;
        for (int s = 0; s < BuildHistory.STEPS; s++) if (BuildSteps.runs(n, s)) { total++; if (s <= n.stage) at = total; }
        liveOf.setText(n.stage < 0 ? "" : "Etapa " + Math.max(1, at) + " de " + total);
        liveLeft.setText(BuildTime.leftWords(n.left));
        if (liveGoOn != null) liveGoOn.setVisibility(wait != null ? View.VISIBLE : View.GONE);
    }

    private void stopAsk() {
        PUi.confirmDanger(a, "Parar a montagem?", "A montagem de " + name + " para. O que já foi feito fica guardado, e a próxima montagem continua dali.",
                "Parar", () -> { Haptics.play(a.getWindow().getDecorView(), Haptics.Word.CLICK); BuildPipeline.cancel(a); });
    }

    /** This game waits in the queue: its place, the game before it, Remove from queue and Open Builds */
    private void queuedCard(BuildQueue.Item queued) {
        LinearLayout c = card();
        c.addView(PUi.text(a, queuedWords(queued), 16, R.color.pn_text, 700));
        String before = before(queued);
        PUi.add(c, PUi.small(a, (before == null ? "Será montado quando os jogos na frente dele terminarem." : "Será montado depois de " + before + ".")
                + " Os arquivos escolhidos aqui entram na montagem dele."), 4);
        String w = BuildPipeline.waitReason();
        if (w != null) PUi.add(c, PUi.small(a, BuildQueue.waitText(w)), 4);
        LinearLayout buttons = PUi.row(a);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        buttons.addView(PUi.button(a, "Tirar da fila", PUi.Kind.TONAL, Haptics.on(Haptics.Word.TICK, v -> PUi.confirmDanger(a, "Tirar da fila?",
                name + " sai da fila e não é montado. Os arquivos não mudam, e o botão Montar põe o jogo na fila de novo.", "Tirar", () -> {
                    if (!BuildPipeline.remove(a, queued.id)) Toasts.makeText(a, name + " está sendo montado agora.", Toast.LENGTH_LONG).show();
                }))), PUi.wrap());
        LinearLayout.LayoutParams ol = PUi.wrap();
        ol.setMarginStart(PUi.dp(a, 12));
        buttons.addView(PUi.button(a, "Abrir Montagens", PUi.Kind.QUIET, Haptics.on(Haptics.Word.CLICK, v -> BuildsPage.open(a, titleId))), ol);
        PUi.add(c, buttons, 12);
        PUi.add(box, c, gap());
        explain(c, () -> show(start("queue", "hourglass", queuedWords(queued), (before == null ? "Será montado quando os jogos na frente dele terminarem." : "Será montado depois de " + before + ".")
                + " Tirar da fila só tira o jogo da fila; os arquivos não mudam.", null), keys(new String[] {"A", "Tirar da fila"}, new String[] {"B", "Voltar"})));
    }

    /** The game just before this one in the queue (the running one, else the waiting one before it), null when none */
    private static String before(BuildQueue.Item it) {
        BuildQueue q = BuildPipeline.queueNow();
        if (q == null) return null;
        String prev = null;
        BuildQueue.Item r = q.running();
        if (r != null) prev = r.name();
        for (BuildQueue.Item w : q.waiting()) { if (w.id == it.id) return prev; prev = w.name(); }
        return prev;
    }

    /** Forja: a build of an earlier version of the app stopped for its kit, which this one brings */
    private boolean kitCame(BuildHistory.Record r) { return dev.peanuts.build.BuildListener.NO_KIT.equals(r.code) && dev.peanuts.build.Kits.kit(a, titleId) != null; }

    /** The game's last build stopped: why, in words, and what helps (the same buttons as Builds › History) */
    private void stopCard(BuildHistory.Record r) {
        LinearLayout c = card();
        c.addView(PUi.text(a, r.companionOnly() ? "O app da segunda tela não foi instalado" : r.cancelled() ? "A última montagem foi parada" : "A última montagem parou", 16, R.color.pn_text, 700));
        String causa = BuildSteps.cause(r.code, r.message);
        if (!assimMesmo()) causa = causa.replace(" Para tentar mesmo assim, abra a página do jogo e toque em Montar assim mesmo.", "");   // só quando o botão está na página
        final String porque = causa;
        PUi.add(c, PUi.body(a, porque), 6);
        LinearLayout acts = new LinearLayout(a);
        acts.setOrientation(LinearLayout.VERTICAL);
        BuildsPage.stopActions(a, acts, r, title, true);
        PUi.add(c, acts, 10);
        PUi.add(box, c, gap());
        explain(c, () -> show(start("stop", "warning", BuildSteps.shortCause(r.code), porque, null), keys(new String[] {"A", "Escolher"}, new String[] {"B", "Voltar"})));
    }

    // ---- What is needed first ----

    /** Keys and firmware are a one-time setup (owner, 2026-11-13): without either, Build waits; the page's button is the missing step */
    private void setup(boolean needKeys, boolean needFonts) {
        String what = needKeys && needFonts ? "Faltam as chaves e o firmware. Toque em Adicionar chaves e depois em Escolher firmware." : needKeys ? "Faltam as chaves. Toque em Adicionar chaves e escolha o seu prod.keys." : "Falta o firmware. Toque em Escolher firmware e escolha a pasta ou o zip dele.";
        LinearLayout c = PUi.inner(a, R.color.pn_warn_tint);
        c.setPadding(PUi.dp(a, 14), PUi.dp(a, 12), PUi.dp(a, 14), PUi.dp(a, 12));
        c.addView(PUi.text(a, what, 15, R.color.pn_text, 700));
        PUi.add(c, PUi.small(a, "Tudo fica neste aparelho. Nada é enviado."), 4);
        LinearLayout buttons = PUi.row(a);
        if (needKeys) buttons.addView(PUi.button(a, "Adicionar chaves…", PUi.Kind.SOFT, Haptics.on(Haptics.Word.TICK, v -> LibrarySettings.pickKeys(a))), PUi.wrap());
        if (needFonts) {
            LinearLayout.LayoutParams lp = PUi.wrap();
            if (needKeys) lp.setMarginStart(PUi.dp(a, 10));
            buttons.addView(PUi.button(a, "Escolher firmware…", PUi.Kind.SOFT, Haptics.on(Haptics.Word.TICK, v -> LibrarySettings.pickFirmwareSource(a))), lp);
        }
        PUi.add(c, buttons, 10);
        PUi.add(c, PUi.button(a, "Ver no tutorial como fazer", PUi.Kind.QUIET, Haptics.on(Haptics.Word.TICK, v -> app.forja.tela.Tutorial.abre(a, "chaves"))), 6, PUi.wrap());
        PUi.add(box, c, gap());
        explain(c, () -> show(start("setup", "key", what, "Chaves e firmware são adicionados uma vez só e valem para todos os jogos. Se faltar uma fonte, alguns jogos podem fechar ao abrir.", null),
                keys(new String[] {"A", needKeys ? "Adicionar chaves" : "Escolher firmware"}, new String[] {"B", "Voltar"})));
    }

    // ---- A built game: what changed since ----

    private UpdateFound.Found found() { return found(a, title); }

    /** What an Import again would add to a built game whose base is a .nup (UpdateFound), from the last scan; null when nothing or not a .nup. An update or DLC
     *  the player left out on the game's page is none (issue #867) */
    static UpdateFound.Found found(Activity a, LibraryScanner.Title t) {
        if (t == null || t.base == null || !t.base.canReimport()) return null;
        FileChoice c = choice(a, t);
        List<UpdateFound.Part> parts = new ArrayList<>();
        for (LibraryScanner.Source s : t.updates) if (!s.needsImport() || c.update(s.version)) parts.add(new UpdateFound.Part(UpdateFound.UPDATE, s.titleId, s.version, !s.needsImport()));
        for (LibraryScanner.Source s : t.dlcs) if (!s.needsImport() || c.dlc(s.titleId)) parts.add(new UpdateFound.Part(UpdateFound.DLC, s.titleId, s.version, !s.needsImport()));
        return UpdateFound.of(parts, t.profileBuilds.keySet());   // (not supportedBuilds: a BUILD title's only, empty for a READY one)
    }

    private String updateName(UpdateFound.Found f) {
        String n = title == null ? null : title.profileBuilds.get(f.update);
        return n != null && !n.isEmpty() ? n : String.valueOf(f.update);
    }

    /** An update or DLC beside a built game's .nup (issue #120): Build with it, or Not now (the cover asks no more for these) */
    private void foundCard(UpdateFound.Found f) {
        LinearLayout c = card();
        String what = UpdateFound.what(f, updateName(f));
        c.addView(PUi.text(a, what, 16, R.color.pn_text, 700));
        PUi.add(c, PUi.small(a, UpdateFound.ask(f, name)), 4);
        boolean seen = f.key().equals(PeanutsPrefs.foundSeen(a, titleId));
        LinearLayout buttons = PUi.row(a);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        buttons.addView(PUi.button(a, f.update > 0 ? "Montar com a atualização " + updateName(f) : "Montar com ela", PUi.Kind.TONAL,
                Haptics.on(Haptics.Word.TICK, v -> importAgain(a, Library.now(), title, companion, this::refresh, f, false))), PUi.wrap());
        if (!seen) {
            LinearLayout.LayoutParams lp = PUi.wrap();
            lp.setMarginStart(PUi.dp(a, 12));
            buttons.addView(PUi.button(a, "Agora não", PUi.Kind.QUIET, Haptics.on(Haptics.Word.TICK, v -> { PeanutsPrefs.foundSeen(a, titleId, f.key()); refresh(); })), lp);
        }
        PUi.add(c, buttons, 12);
        PUi.add(box, c, gap());
        explain(c, () -> show(start("found", "update", what, UpdateFound.ask(f, name), null), keys(new String[] {"A", "Montar com ela"}, new String[] {"Y", "Jogar"}, new String[] {"B", "Voltar"})));
    }

    /**
     * Rebuild: makes again what no longer fits this app version and updates the companion, keeping the .nup. Quick when little changed. "Built with 0.1.7"
     * (BuiltWith) says which release made the shaders: a quiet line, or a warning that points here for older ones; read off the main thread once a page
     */
    private void rebuild() {
        LinearLayout c = card();
        c.addView(PUi.text(a, "Montar de novo", 16, R.color.pn_text, 700));
        TextView built = PUi.small(a, "");
        built.setVisibility(View.GONE);
        PUi.add(c, built, 4);
        boolean direct = title.base != null && title.base.isDirect();
        PUi.add(c, PUi.small(a, "Refaz o que não serve mais para esta versão do app e atualiza o app da segunda tela. "
                + (direct && !PeanutsPrefs.directNsp(a) ? "Faz a cópia montada, e o jogo passa a rodar sem o original." : direct ? "Lê os seus arquivos NSP/XCI originais direto, sem cópia .nup, e é rápido quando pouca coisa mudou."
                + (nupForPrograms() != null ? " Ele tem outros jogos dentro, que precisam de um .nup: Montar de novo faz um com os seus arquivos antes (" + nupForPrograms()
                        + ") e apaga a pasta direta quando a montagem fica pronta."
                : directChoiceOk() ? "" : " A atualização ou DLC escolhida aqui precisa de um .nup: Montar de novo faz um com os seus arquivos antes e apaga a pasta direta quando a montagem fica pronta.")
                : title.base != null && title.base.plainNsp ? "Usa o seu NSP original e é rápido quando pouca coisa mudou."
                : "Mantém o .nup do jogo e é rápido quando pouca coisa mudou.")), 4);
        Button b = PUi.button(a, BuildPipeline.queueing() ? "Pôr na fila" : "Montar de novo", PUi.Kind.TONAL, Haptics.on(Haptics.Word.TICK, v -> startBuild()));
        b.setEnabled(blocked() == null && PeanutsPrefs.hasKeys(a) && PeanutsPrefs.hasFonts(a));
        PUi.add(c, b, 12, PUi.wrap());
        PUi.add(box, c, gap());
        explain(c, () -> show(start("rebuild", "build", "Montar de novo", "Refaz o que não serve mais para esta versão do app e atualiza o app da segunda tela. "
                + "Jogar continua funcionando com a montagem atual até a nova ficar pronta.", null), keys(new String[] {"A", "Montar de novo"}, new String[] {"Y", "Jogar"}, new String[] {"B", "Voltar"})));
        if (title.packDir == null) return;
        File pack = title.packDir;
        String id = titleId;
        new Thread(() -> {
            BuiltWith.Result r = BuiltWith.of(pack, id, dev.peanuts.app.BuildConfig.NX_DMSH_VK_CHAIN, dev.peanuts.app.BuildConfig.NX_DMSH_CHAIN);
            boolean kitChanged = dev.peanuts.build.PnkStore.changedSince(a, id, pack);   // a .pnk kit installed, updated or removed since this build
            a.runOnUiThread(() -> {
                if (!built.isAttachedToWindow()) return;
                String label = BuiltWith.label(r), warning = BuiltWith.warning(r), note = BuiltWith.note(r);
                if (kitChanged) warning = dev.peanuts.build.PnkStore.KIT_CHANGED;   // the build is of another .pnk kit: it needs a build, whatever made its shaders
                if (warning != null) { built.setText(warning); built.setTextColor(PUi.col(a, R.color.pn_danger)); }
                else if (label != null) built.setText(note != null ? label + ". " + note : label + ".");
                built.setVisibility(built.getText().length() == 0 ? View.GONE : View.VISIBLE);
            });
        }, "peanuts-built-with").start();
    }

    // ---- The game files ----

    private void files(long[] without, boolean building) {
        section("Arquivos do jogo");
        boolean wide = GamePage.wide(a);
        LinearLayout row = null;
        if (wide) {
            row = PUi.row(a);
            row.setBaselineAligned(false);
            PUi.add(box, row, 6);
        }
        LinearLayout list = wide ? null : PUi.add(box, PUi.listCard(a), 6);
        // whether this app version knows the version that goes in: the update's, else the base's (its card carries the mark)
        LibraryScanner.VersionState vs = chosenVersionState();
        int markColor = vs == LibraryScanner.VersionState.RECOMMENDED ? R.color.pn_leaf : vs == LibraryScanner.VersionState.SUPPORTED_OTHER ? R.color.pn_text_2
                : vs == LibraryScanner.VersionState.UNSUPPORTED ? R.color.pn_danger : 0;
        String mark = vs == LibraryScanner.VersionState.RECOMMENDED ? "Recomendado" : vs == LibraryScanner.VersionState.SUPPORTED_OTHER ? "Compatível, primeira montagem mais lenta"
                : vs == LibraryScanner.VersionState.UNSUPPORTED ? "Não testado" : null;
        Object[] baseMark = chosenUpdate == null && mark != null && probing == null ? new Object[] {mark, markColor} : null;   // probing: no mark until the picked update is read
        Object[] upMark = chosenUpdate != null && mark != null && probing == null ? new Object[] {mark, markColor} : null;
        // Base
        LibraryScanner.Source b = title.base;
        List<File> directMissing = directMissing();
        boolean baseGone = b != null && (!b.file.exists() || !directMissing.isEmpty());
        boolean directNew = isDirectBuild();
        String baseName = b == null ? null : b.isDirect() ? directBaseName(b) : b.file.getName();
        String baseValue = b == null ? "Nada encontrado" : b.isDirect() ? "NSP/XCI direto" : b.isDump() ? "Pasta de cópia" : b.plainNsp ? "NSP sem criptografia" : b.isNup() ? ".nup" : versionText(b.version);
        String kind = b == null ? "" : b.isDirect() ? "Lê os seus arquivos NSP/XCI originais" : b.isDump() || b.plainNsp ? "Usado como está" : b.isNup() ? "Feito antes com os seus arquivos do jogo"
                : directNew ? "NSP ou XCI, lido direto" : (dev.peanuts.build.Compressed.kind(b.file).isEmpty() ? "NSP ou XCI" : dev.peanuts.build.Compressed.kind(b.file)) + ", importado antes";
        String baseLine = b == null ? "" : baseGone ? (directMissing.isEmpty() ? "Não está mais onde foi encontrado" : dev.peanuts.build.NspDirect.missingSummary(directMissing) + " faltando") : kind;
        View base = fileCard(wide, "game", b != null && (b.isDump() || b.isNup()) && b.version > 0 ? "Base " + versionText(b.version) : "Base", wide ? baseValue : (b == null ? "Nada encontrado" : baseLine),
                wide ? baseLine : null, baseGone ? R.color.pn_danger : 0, baseName, baseMark, null);
        place(row, list, base, 0);
        explain(base, () -> show(start("base", "game", "Base", b == null ? "Nenhum jogo base encontrado. A pasta só tem atualização ou DLC."
                : !directMissing.isEmpty() ? dev.peanuts.build.NspDirect.missingSummary(directMissing) + " não está mais onde o app encontrou. "
                        + "Ponha de volta o arquivo NSP/XCI original que falta antes de jogar ou montar de novo."
                : baseGone ? b.file.getName() + " não está mais onde o app encontrou. Toque em Procurar de novo ou escolha a pasta dos jogos outra vez em Ajustes › Biblioteca."
                : (b.isDirect() ? "NSP/XCI direto: o jogo lê os seus arquivos NSP/XCI originais, sem cópia .nup. Deixe os arquivos onde estão."
                : b.isDump() ? "Uma pasta de cópia: a montagem usa como está." : b.plainNsp ? "A montagem usa este NSP sem criptografia no próprio lugar." : b.isNup() ? "Um .nup feito com os seus arquivos do jogo: Montar e Montar de novo usam como está. Importar de novo refaz o arquivo."
                : directNew ? "Um NSP ou XCI: a montagem lê direto, sem cópia .nup (Ajustes › Biblioteca › Ficar só com o arquivo original). Deixe os arquivos originais onde estão."
                : "Um NSP ou XCI: a montagem importa antes para um arquivo .nup.") , baseName), keys(new String[] {"B", "Voltar"})));
        if (b != null && b.plainNsp) {
            plaintextAddOns(row, list, wide, b);
            return;
        }
        // Update
        boolean updateGone = chosenUpdate != null && !chosenUpdate.file.exists();
        LibraryScanner.Source newest = title.updates.isEmpty() ? null : title.updates.get(0);
        String upValue = probing != null ? "Lendo…" : chosenUpdate == null ? (title.updates.isEmpty() ? "Nada encontrado" : "Nenhum") : versionWords(chosenUpdate.version);
        boolean out = chosenUpdate == null && !title.updates.isEmpty();   // left out by the player
        boolean again = updateDiffers(a, title);
        String upLine = probing != null ? probing.getName() : updateGone ? "Não está mais onde foi encontrado"
                : again ? (title.status == LibraryScanner.Status.READY ? "Importar de novo " + (out ? "tira ela" : "coloca ela") : "Montar importa de novo para " + (out ? "tirar ela" : "colocar ela"))
                : out ? "Deixada de fora por você" : chosenUpdate == null ? "" : newest != null && chosenUpdate.version == newest.version ? "A mais nova encontrada" : "Escolhida por você";
        View.OnClickListener pick = building ? null : v -> { Haptics.play(v, Haptics.Word.TICK); chooseUpdate(); };
        // a list's row: "Update 1.2.0" over its line, else "Update" over "None found" (as Base and DLC)
        View up = fileCard(wide, "update", wide || chosenUpdate == null || probing != null ? "Atualização" : "Atualização " + upValue,
                wide ? upValue : probing != null ? "Lendo " + upLine : chosenUpdate == null ? (out ? upValue + ". " + upLine : upValue) : upLine, wide ? upLine : null, updateGone && probing == null ? R.color.pn_danger : 0, null,
                upMark, pick == null ? null : new Object[] {chosenUpdate == null ? "Escolher" : "Escolher outra", pick});
        place(row, list, up, 1);
        explain(up, () -> {
            if (probing != null) { show(start("update", "update", "Atualização", "Lendo a atualização que você escolheu: a versão dela decide o que será montado, por isso o botão Montar espera "
                    + "por ela.", probing.getName()), keys(yKey(), new String[] {"B", "Voltar"})); return; }
            String text = (chosenUpdate == null ? (title.updates.isEmpty() ? "Nenhuma atualização foi encontrada para este jogo. A base é montada sozinha." : "Nenhuma atualização entra, como você escolheu. Em Escolher estão as encontradas.")
                    : updateGone ? chosenUpdate.file.getName() + " não está mais onde o app encontrou. Escolha de novo."
                    : (newest != null && chosenUpdate.version == newest.version ? "A atualização mais nova encontrada nas suas pastas." : "A atualização que você escolheu."))
                    + (again ? " O .nup do jogo tem " + (inside(title) == 0 ? "sem atualização" : "atualização " + versionWords(inside(title))) + " agora: " + upLine + "." : "") + (title.supportedBuilds.isEmpty() ? ""
                    : " Esta versão do app monta " + supportedShortText() + "." + (vs == LibraryScanner.VersionState.SUPPORTED_OTHER ? " A primeira montagem é mais lenta: ela olha todos os shaders."
                    : vs == LibraryScanner.VersionState.UNSUPPORTED ? " " + (out ? "Escolher" : "Escolher outra") + " tem as outras encontradas e Sem atualização, ou Montar assim mesmo, abaixo, tenta com esta." : ""));
            show(start("update", "update", "Atualização " + upValue, text, chosenUpdate == null ? null : chosenUpdate.file.getName()), keys(building ? null : new String[] {"A", chosenUpdate == null ? "Escolher" : "Escolher outra"},
                    yKey(), new String[] {"B", "Voltar"}));
        });
        // DLC
        List<String> names = new ArrayList<>();
        List<LibraryScanner.Source> found = dlcs();
        FileChoice choice = choice(a, title);
        List<String> left = new ArrayList<>();   // left out by the player
        for (LibraryScanner.Source d : found) (choice.dlc(d.titleId) ? names : left).add(dlcName(d, found));
        List<File> added = new ArrayList<>();
        for (File f : extraDlc) { boolean known = false; for (LibraryScanner.Source d : title.dlcs) if (d.file.equals(f)) known = true; if (!known) { names.add(f.getName()); added.add(f); } }
        int dlcAll = names.size() + left.size();
        String dlcValue = dlcAll == 0 ? "Nada encontrado" : left.isEmpty() ? (dlcAll == 1 ? "1 encontrada" : dlcAll + " encontrado(s)") : names.isEmpty() ? "Nenhuma de " + dlcAll : names.size() + " de " + dlcAll;
        String dlcLine = dlcAll == 0 ? "" : names.isEmpty() ? "Deixada de fora por você" : String.join(", ", names);
        String dlcAct = found.isEmpty() ? "Adicionar" : "Escolher";
        View.OnClickListener add = building ? null : v -> { Haptics.play(v, Haptics.Word.TICK); chooseDlc(); };
        String note = without == null ? null : String.format(Locale.getDefault(), "Montado sem %,d dos seus %,d shaders", without[0], without[1]);
        View dlc = fileCard(wide, "dlc", wide ? "DLC" : "DLC", wide ? dlcValue : (dlcAll == 0 ? "Nada encontrado" : left.isEmpty() ? dlcLine : dlcValue + ". " + dlcLine), wide ? dlcLine : null, 0, null,
                note == null ? null : new Object[] {note, R.color.pn_danger}, add == null ? null : new Object[] {dlcAct, add});
        place(row, list, dlc, 2);
        explain(dlc, () -> show(start("dlc", "dlc", "DLC", (dlcAll == 0 ? "Nenhuma DLC foi encontrada para este jogo." : names.isEmpty() ? "Nenhuma DLC entra, como você escolheu." : (left.isEmpty() ? "Encontrado: " : "Entra: ") + String.join(", ", names) + ".")
                + (left.isEmpty() ? "" : " Fica de fora: " + String.join(", ", left) + ".") + (note == null ? "" : " " + note + ". Eles vêm com uma DLC que não foi importada: o jogo base funciona, e o que a DLC acrescenta é desenhado sem eles. "
                + "Importar de novo pega a DLC encontrada agora.") + (found.isEmpty() ? " Adicionar deixa você escolher um arquivo de DLC." : " Escolher deixa uma de fora ou adiciona um arquivo."), null),
                keys(building ? null : new String[] {"A", dlcAct}, yKey(), new String[] {"B", "Voltar"})));
        // the DLC added here: each can be taken out again
        for (File f : added) {
            LinearLayout r = PUi.row(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            TextView n = PUi.small(a, "Adicionada por você: " + f.getName());
            n.setSingleLine(true);
            n.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            r.addView(n, PUi.weight());
            Button rm = PUi.button(a, "Tirar", PUi.Kind.QUIET, Haptics.on(Haptics.Word.TICK, v -> { extraDlc.remove(f); saveDlc(); refresh(); }));
            rm.setContentDescription("Tirar " + f.getName());
            rm.setEnabled(!building);
            r.addView(rm, PUi.wrap());
            PUi.add(box, r, 4);
        }
    }

    private void plaintextAddOns(LinearLayout row, LinearLayout list, boolean wide, LibraryScanner.Source base) {
        String version = base.version < 0 ? "Ao lado deste arquivo" : versionWords(base.version);
        String updates = "A montagem usa as versões encontradas ao lado deste arquivo.";
        place(row, list, fileCard(wide, "update", "Atualização", wide ? version : updates, wide ? updates : null, 0, null, null, null), 1);
        String dlc = "Arquivos de DLC ao lado dele também são lidos.";
        place(row, list, fileCard(wide, "dlc", "DLC", wide ? "Da mesma pasta" : dlc, wide ? dlc : null, 0, null, null, null), 2);
    }

    // ---- What goes in (issue #867) ----

    /** The player's own choice: the version picked on the Update card (FileChoice.ANY: none, or one that is not found any more: the newest found goes in) and
     *  the DLC left out */
    static FileChoice choice(android.content.Context a, LibraryScanner.Title t) {
        return t.base != null && t.base.plainNsp ? FileChoice.ALL
                : new FileChoice(LibraryScanner.takeUpdate(a, t), PeanutsPrefs.skipDlc(a, t.titleId));
    }

    /** The updates to choose from, newest first, each version once: one inside the .nup and in a file of its own is the file, which an import can take */
    private List<LibraryScanner.Source> updates() {
        Map<Long, LibraryScanner.Source> by = new java.util.TreeMap<>(java.util.Collections.reverseOrder());
        for (LibraryScanner.Source u : title.updates) {
            LibraryScanner.Source was = by.get(u.version);
            if (was == null || !was.needsImport() && u.needsImport()) by.put(u.version, u);
        }
        return new ArrayList<>(by.values());
    }

    /** The DLC found, each once (inside the .nup and in a file of its own: the file) */
    private List<LibraryScanner.Source> dlcs() {
        Map<String, LibraryScanner.Source> by = new java.util.LinkedHashMap<>();
        for (LibraryScanner.Source d : title.dlcs) {
            LibraryScanner.Source was = by.get(d.titleId);
            if (was == null || !was.needsImport() && d.needsImport()) by.put(d.titleId, d);
        }
        return new ArrayList<>(by.values());
    }

    /** A DLC's name, else its file's; with its title ID when another one found is named the same (several in one file) */
    private static String dlcName(LibraryScanner.Source d, List<LibraryScanner.Source> all) {
        String n = d.name.isEmpty() ? d.file.getName() : d.name;
        for (LibraryScanner.Source o : all) if (o != d && n.equals(o.name.isEmpty() ? o.file.getName() : o.name)) return n + " (" + d.titleId + ")";
        return n;
    }

    /** The update inside the .nup the game has, 0 when it has none (or is no .nup) */
    private static long inside(LibraryScanner.Title t) {
        long v = 0;
        for (LibraryScanner.Source u : t.updates) if (!u.needsImport()) v = Math.max(v, u.version);
        return v;
    }

    /** The .nup the game has holds another update than the player chose: only an import makes it so */
    private static boolean updateDiffers(Activity a, LibraryScanner.Title t) {
        if (t.base == null || !t.base.canReimport()) return false;
        long want = choice(a, t).update;
        return want != FileChoice.ANY && want != inside(t);
    }

    /** The same, or it holds DLC the player left out. Build then imports again first, with its question; what cannot ask (Build all, the control interface) leaves
     *  the game out */
    static boolean differs(Activity a, LibraryScanner.Title t) {
        if (t.base == null || !t.base.canReimport()) return false;
        FileChoice c = choice(a, t);
        for (LibraryScanner.Source d : t.dlcs) if (!d.needsImport() && !c.dlc(d.titleId)) return true;
        return updateDiffers(a, t);
    }

    /** ", recommended", ", supported" or ", untested" for a version, when the profile names its builds */
    private String stateWord(long version) {
        java.util.Set<Long> known = title.supportedBuilds.isEmpty() ? title.profileBuilds.keySet() : title.supportedBuilds.keySet();   // a built game has the second only
        return known.isEmpty() ? "" : !known.contains(version) ? ", não testada" : version == title.recommendedVersion ? ", recomendada" : ", compatível";
    }

    private void pickUpdateFile() { LibrarySettings.pickFile(a, REQ_UPDATE, "Escolha a atualização (.nsp, .nsz, .xci ou .xcz)"); }
    private void pickDlcFile() { LibrarySettings.pickFile(a, REQ_DLC, "Escolha uma DLC (.nsp, .nsz, .xci ou .xcz)"); }

    /** Which update goes in: each one found with whether this app knows it, none, or a file; the file picker at once when none was found */
    private void chooseUpdate() {
        List<LibraryScanner.Source> ups = updates();
        if (ups.isEmpty()) { pickUpdateFile(); return; }
        CharSequence[] labels = new CharSequence[ups.size() + 1];
        int at = ups.size();
        for (int i = 0; i < ups.size(); i++) {
            LibraryScanner.Source u = ups.get(i);
            labels[i] = "Atualização " + versionWords(u.version) + stateWord(u.version) + "\n" + (u.needsImport() ? u.file.getName() + (title.base != null && u.file.equals(title.base.file) ? ", junto com o jogo" : "") : "No .nup do jogo");
            if (chosenUpdate != null && chosenUpdate.version == u.version) at = i;
        }
        long base = LibraryScanner.baseVersion(title);
        labels[ups.size()] = "Sem atualização" + "\nO jogo base, " + versionWords(base) + stateWord(base);
        new Sheet(a).setTitle("Atualização").setSingleChoiceItems(labels, at, (d, w) -> {
            d.dismiss();
            Haptics.play(a.getWindow().getDecorView(), Haptics.Word.TICK);
            chooseUpdate(w < ups.size() ? ups.get(w) : null, w == 0);
        }).setPositiveButton("Escolher um arquivo…", (d, w) -> pickUpdateFile()).setNegativeButton("Cancelar", null).show();
    }

    /** u: the update that goes in (null: none). The newest found is no choice of its own: a newer one found later goes in by itself, as before */
    private void chooseUpdate(LibraryScanner.Source u, boolean newest) {
        String path = u == null ? null : u.file.getPath();
        PeanutsPrefs.takeUpdate(a, titleId, u == null ? FileChoice.NONE : newest || u.version <= 0 ? FileChoice.ANY : u.version);
        if (u == null || newest && !path.equals(PeanutsPrefs.chosenUpdate(a, titleId))) path = null;   // (a file picked outside the folders is found again only by its path)
        PeanutsPrefs.chosenUpdate(a, titleId, path);
        probing = null;
        chosenUpdate = u;
        choiceChanged();
    }

    /** Which of the DLC found go in, and a file to add; the file picker at once when none was found */
    private void chooseDlc() {
        List<LibraryScanner.Source> all = dlcs();
        if (all.isEmpty()) { pickDlcFile(); return; }
        FileChoice c = choice(a, title);
        CharSequence[] labels = new CharSequence[all.size()];
        boolean[] in = new boolean[all.size()];
        for (int i = 0; i < in.length; i++) { labels[i] = dlcName(all.get(i), all); in[i] = c.dlc(all.get(i).titleId); }
        new Sheet(a).setTitle("DLC que entra").setMultiChoiceItems(labels, in, (d, w, on) -> in[w] = on)
                .setPositiveButton("Pronto", (d, w) -> {
                    List<String> out = new ArrayList<>(c.without);   // one not found now stays left out
                    for (int i = 0; i < in.length; i++) { out.remove(all.get(i).titleId.toUpperCase(Locale.ROOT)); if (!in[i]) out.add(all.get(i).titleId); }
                    PeanutsPrefs.skipDlc(a, titleId, out);
                    choiceChanged();
                }).setNeutralButton("Adicionar um arquivo…", (d, w) -> pickDlcFile()).setNegativeButton("Cancelar", null).show();
    }

    /** A choice of what goes in: the page, and the cover's mark of whether this app knows the version */
    private void choiceChanged() {
        if (title.status == LibraryScanner.Status.BUILD) title.versionState = LibraryScanner.versionState(a, title);
        refresh();
    }

    /** A card into the wide row (three of the same width) or a row into the narrow list */
    private void place(LinearLayout row, LinearLayout list, View v, int at) {
        if (row != null) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
            if (at > 0) lp.setMarginStart(PUi.dp(a, 8));
            row.addView(v, lp);
        } else list.addView(v);
    }

    /**
     * A game file: on a wide page a card (icon and name, its value big, a line, the mark of whether this app knows it, its action at the bottom); on a phone a row
     * of the list (icon, name over line and mark, its action at the end). mark: {words, colour}; action: {label, listener}; the whole card is its action's target
     */
    private View fileCard(boolean wide, String icon, String head, CharSequence value, CharSequence line, int lineColor, String file, Object[] mark, Object[] action) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(wide ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        int p = PUi.dp(a, wide ? 12 : 10);
        c.setPadding(p, PUi.dp(a, wide ? 12 : 8), p, PUi.dp(a, wide ? 10 : 8));
        c.setMinimumHeight(PUi.dp(a, wide ? 128 : 60));
        c.setBackground(ThemeParts.pressable(a, wide ? ThemeParts.Part.CARD : ThemeParts.Part.ROW, wide ? PUi.col(a, R.color.pn_card) : Color.TRANSPARENT, PUi.dp(a, wide ? 16 : 14), wide ? PUi.col(a, R.color.pn_card_stroke) : 0, wide ? PUi.dp(a, 1) : 0));
        c.setFocusable(true);
        TextView tile = PUi.text(a, "", 17, R.color.pn_text, 400);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(ThemeParts.surface(a, ThemeParts.Part.TILE, PUi.col(a, R.color.pn_tint), PUi.dp(a, 11), 0, 0));
        tile.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        Icons.tile(tile, icon);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView h = PUi.text(a, head, wide ? 14 : 15, R.color.pn_text, 600);
        h.setSingleLine(true);
        h.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (wide) {
            LinearLayout top = PUi.row(a);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(tile, new LinearLayout.LayoutParams(PUi.dp(a, 30), PUi.dp(a, 30)));
            LinearLayout.LayoutParams hl = PUi.weight();
            hl.setMarginStart(PUi.dp(a, 8));
            top.addView(h, hl);
            c.addView(top);
            TextView v = PUi.text(a, value == null ? "" : value, 16, R.color.pn_text, 700);
            v.setSingleLine(true);
            v.setEllipsize(android.text.TextUtils.TruncateAt.END);
            PUi.add(c, v, 6);
        } else {
            c.setGravity(Gravity.CENTER_VERTICAL);
            c.addView(tile, new LinearLayout.LayoutParams(PUi.dp(a, 36), PUi.dp(a, 36)));
            col.setPadding(PUi.dp(a, 12), 0, PUi.dp(a, 8), 0);
            col.addView(h);
            if (value != null && value.length() > 0) {
                TextView v = PUi.text(a, value, 13, lineColor != 0 ? lineColor : R.color.pn_text_2, 400);
                v.setMaxLines(2);
                v.setEllipsize(android.text.TextUtils.TruncateAt.END);
                col.addView(v);
            }
        }
        LinearLayout lines = wide ? c : col;
        if (wide && line != null && line.length() > 0) {
            TextView l = PUi.text(a, line, 12, lineColor != 0 ? lineColor : R.color.pn_text_2, 400);
            l.setMaxLines(2);
            l.setEllipsize(android.text.TextUtils.TruncateAt.END);
            PUi.add(c, l, 2);
        }
        if (wide && file != null) {
            TextView f = PUi.text(a, file, 12, R.color.pn_text_2, 400);
            f.setSingleLine(true);
            f.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            PUi.add(c, f, 2);
        }
        if (mark != null) {
            TextView m = PUi.text(a, (String) mark[0], 12, (Integer) mark[1] != 0 ? (Integer) mark[1] : R.color.pn_text_2, 700);
            Drawable ok = (Integer) mark[1] == R.color.pn_leaf ? Icons.get(a, "check", Icons.Ink.NORMAL) : null;
            if (ok != null) {   // the app's ready mark (Builds' too): a check in a round circle. Icons.get, not getDrawable: the icon's ink is a theme attribute
                ok = ok.mutate();
                ok.setTint(PUi.col(a, R.color.pn_on_leaf));
                android.graphics.drawable.LayerDrawable dot = new android.graphics.drawable.LayerDrawable(new Drawable[] { PUi.round(PUi.col(a, R.color.pn_leaf), PUi.dp(a, 999), 0, 0), ok });
                int s = PUi.dp(a, 16), in = PUi.dp(a, 3);
                dot.setLayerInset(1, in, in, in, in);
                dot.setBounds(0, 0, s, s);
                m.setCompoundDrawablesRelative(dot, null, null, null);
                m.setCompoundDrawablePadding(PUi.dp(a, 6));
            }
            m.setGravity(Gravity.CENTER_VERTICAL);
            PUi.add(lines, m, 4, PUi.wrap());
        }
        if (!wide) c.addView(col, PUi.weight());
        if (action != null) {
            TextView act = PUi.text(a, (String) action[0], 13, R.color.pn_accent, 700);
            act.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            if (wide) {
                c.addView(new android.widget.Space(a), new LinearLayout.LayoutParams(1, 0, 1));   // a Space asks for no height of its own (a View would take all a short page offers)
                PUi.add(c, act, 6, PUi.wrap());
            } else c.addView(act, PUi.wrap());
            c.setClickable(true);
            c.setOnClickListener((View.OnClickListener) action[1]);
        }
        c.setContentDescription(head + ". " + (value == null ? "" : value) + (line == null ? "" : ". " + line) + (mark == null ? "" : ". " + mark[0]) + (action == null ? "" : ". " + action[0]));
        return c;
    }

    // ---- Kit and companion ----

    /** The game's build kit and companion, each in a row of the same parts (KitRows): which version, whether a newer one is there, and what to do now */
    private void kitAndCompanion(boolean building) {
        section("Kit e segunda tela");
        LinearLayout list = PUi.add(box, PUi.listCard(a), 6);
        View old = KitsUi.sheetRow(a, titleId, title.name, title.packDir);   // an APK that downloads its own kits: the one it builds with and its What's new
        if (old != null) list.addView(old);
        KitRows rows = new KitRows(a, list, titleId, title.name, true, building ? null : this::afterPnkImported);
        explain(((ViewGroup) rows.kit()).getChildAt(0), () -> show(start("kit", "kit", "Kit de montagem", "O que o app precisa saber deste jogo para montar: os ajustes, a lista de shaders e as correções. Os kits melhoram "
                + "sem precisar atualizar o app.", null), keys(new String[] {"A", "Versões"}, yKey(), new String[] {"B", "Voltar"})));
        explain(((ViewGroup) rows.companion()).getChildAt(0), () -> show(start("companion", "companion", "Segunda tela", "Uma página feita para este jogo, que aparece na segunda tela enquanto ele roda: mapa, números, itens.", null),
                keys(new String[] {"A", "Versões"}, yKey(), new String[] {"B", "Voltar"})));
        if (companion == null || title.status == LibraryScanner.Status.READY) return;
        PUi.Setting with = new PUi.Setting(a, "", "Instalar também o app da segunda tela", null).value(companionLine());   // not built yet: it goes beside the build
        with.toggle(a, installCompanion, (v, on) -> {
            Haptics.toggle(v, on);
            installCompanion = on;
            PeanutsPrefs.installCompanion(a, titleId, on);
            with.value(companionLine());
        });
        tile(with, "companion");
        list.addView(with.view);
    }

    // ---- Where and how ----

    private void whereAndHow(boolean building) {
        section("Onde e como");
        LinearLayout list = PUi.add(box, PUi.listCard(a), 6);
        // Destination
        String chosenFolder = PeanutsPrefs.chosenBuildDir(a, titleId);
        String defaultFolder = PeanutsPrefs.buildDir(a);
        String lugar = app.forja.core.Lugar.cartao(app.forja.tela.PastasDeJogos.montados(a)) == null ? "Memória do aparelho" : "Cartão SD";
        CharSequence dest = chosenFolder != null ? chosenFolder : defaultFolder != null ? "Padrão: " + defaultFolder
                : PeanutsPrefs.semCartao(a) == null ? lugar : "O cartão SD não está no aparelho, ou parou de responder. A montagem vai para: " + lugar.toLowerCase(java.util.Locale.ROOT);
        PUi.Setting destination = new PUi.Setting(a, "🗂️", "Destino", building ? null : Haptics.on(Haptics.Word.TICK, v -> pickBuildFolder())).value(dest);
        if (!building) destination.chevron(a);
        destination.view.setEnabled(!building);
        tile(destination, "folder");
        list.addView(destination.view);
        explain(destination.view, () -> show(start("destination", "folder", "Destino", "Onde fica a montagem: o .nup e o pacote. O padrão é a primeira pasta de montagem de Ajustes › Biblioteca; "
                + "Adicionar pasta, lá, põe outra.", dest), keys(building ? null : new String[] {"A", "Mudar"}, yKey(), new String[] {"B", "Voltar"})));
        // Space
        PUi.Setting space = new PUi.Setting(a, "💾", "Espaço", null);
        tile(space, "storage");
        list.addView(space.view);
        space(space);
        // Time
        BuildTime.Estimate e = estimate();
        PUi.Setting time = new PUi.Setting(a, "⏱️", "Tempo", null).value(e.sentence());
        tile(time, "clock");
        list.addView(time.view);
        explain(time.view, () -> show(start("time", "clock", "Tempo", "Quanto demoraram, etapa por etapa, as montagens deste tamanho neste aparelho. A etapa dos shaders é a que mais demora: os "
                + "shaders do jogo são feitos para este aparelho. Continua com a tela apagada.", e.sentence()), keys(yKey(), new String[] {"B", "Voltar"})));
    }

    private static void tile(PUi.Setting s, String icon) {
        if (s.view.getChildAt(0) instanceof TextView) Icons.tile((TextView) s.view.getChildAt(0), icon);
    }

    /** The Companion row's line, as the choice and the disk are now */
    private CharSequence companionLine() {
        String installed = companion == null ? null : CompanionPort.installedVersion(title.companionRoot(), companion.packageName);
        return companion == null ? "Nenhum para este jogo ainda"
                : installed == null ? "Versão " + companion.version + ", " + size(companion.size) + (installCompanion ? ", depois da montagem" : ", não instalado")
                : installed.equals(companion.version) ? "Versão " + installed + " instalado, em dia"
                : "Versão " + installed + " instalado, versão " + companion.version + " " + (installCompanion ? "depois da montagem" : "available");
    }

    /**
     * A dump-folder or .nup base's size on disk, cached across pages by title ID (Engage's dump folder alone is 206,874 files: the recursive walk is real I/O
     * and never runs on the UI thread). Only an estimate, so a process-lifetime cache (never invalidated by a rescan) is a fair trade
     */
    private static final java.util.concurrent.ConcurrentHashMap<String, Long> ON_DISK_CACHE = new java.util.concurrent.ConcurrentHashMap<>();
    private boolean computingSpace;

    /**
     * The Space row (P4/SpaceEstimate §3.2): warn-only, never stops Build. The import against the game folder's volume, the pack against the build's volume;
     * the need against what is free there as a bar under the words. A dump folder or .nup not yet measured says "Checking space…" and is measured on a thread
     */
    private void space(PUi.Setting row) {
        boolean rawImport = title.base != null && title.base.needsImport();
        boolean needsImport = rawImport && !isDirectBuild();   // direct NSP/XCI: no .nup copy, the pack is made from the files as they are
        long importBytes = 0, unpackBytes = 0;
        if (rawImport) {
            List<LibraryScanner.Source> in = new ArrayList<>();
            in.add(title.base);
            if (chosenUpdate != null && chosenUpdate.needsImport()) in.add(chosenUpdate);
            FileChoice c = choice(a, title);
            for (LibraryScanner.Source d : title.dlcs) if (d.needsImport() && c.dlc(d.titleId)) in.add(d);
            for (LibraryScanner.Source s : in) { importBytes += s.importBytes(); unpackBytes += s.unpack; }
            for (File f : extraDlc) importBytes += f.length();
        }
        Long cachedBasis = rawImport || title.base == null ? null : ON_DISK_CACHE.get(titleId);
        if (!rawImport && title.base != null && title.base.isDirect() && cachedBasis == null) {   // a direct game: the size of the files its folder names
            dev.peanuts.build.NspDirect.Manifest m = directManifest();
            if (m != null) { cachedBasis = m.referencedBytes(); ON_DISK_CACHE.put(titleId, cachedBasis); }
        }
        if (!rawImport && title.base != null && cachedBasis == null) {
            row.value("Vendo o espaço…");
            if (!computingSpace) {
                computingSpace = true;
                File baseFile = title.base.file;
                new Thread(() -> {
                    long size = SpaceEstimate.onDiskBytes(baseFile);
                    ON_DISK_CACHE.put(titleId, size);
                    a.runOnUiThread(() -> { if (current == this && box != null && box.isAttachedToWindow()) render(); });
                }, "peanuts-space").start();
            }
            return;
        }
        long packBasis = rawImport ? importBytes : (cachedBasis != null ? cachedBasis : 0L);
        long copyBytes = needsImport ? importBytes + unpackBytes : 0L;
        String unpack = needsImport ? SpaceEstimate.unpackSentence(unpackBytes) : "";
        // a build folder (Settings › Library › Build folder), when set, is where this title's .nup and pack both go instead: its volume, not the game folder's
        String root = PeanutsPrefs.chosenBuildDir(a, titleId);
        File buildGameDir = root == null ? PeanutsPrefs.buildGameDir(a, titleId) : PeanutsPrefs.buildGameDir(root, titleId);
        File importDest = buildGameDir != null ? buildGameDir : PeanutsPrefs.homeFor(a, title.base == null ? null : title.base.file);
        File packVolume = buildGameDir != null ? new File(buildGameDir, "pack") : dev.peanuts.app.AppStorage.root(a);
        String warn = SpaceEstimate.warning(copyBytes, packBasis, needsImport, importDest, packVolume);
        long need = SpaceEstimate.totalNeeded(copyBytes, packBasis, needsImport);
        long free = SpaceEstimate.freeBytes(packVolume);
        boolean known = free > 0 && free != Long.MAX_VALUE;   // (MAX_VALUE: the volume is not known)
        String words = "Precisa de cerca de " + SpaceEstimate.words(need) + (known ? ". " + SpaceEstimate.words(free) + " livres lá." : ", uma estimativa.");
        row.value(warn != null ? warn + unpack + " Dá para montar mesmo assim, mas o espaço pode acabar no meio." : words + unpack);
        if (warn != null) row.value.setTextColor(PUi.col(a, R.color.pn_danger));
        if (known) {
            ProgressBar bar = Strip.card(a);
            bar.setMax(100);
            bar.setProgress((int) Math.max(2, Math.min(100, need * 100 / free)));
            if (warn != null) bar.setProgressTintList(android.content.res.ColorStateList.valueOf(PUi.col(a, R.color.pn_danger)));
            ViewGroup col = (ViewGroup) row.value.getParent();
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = PUi.dp(a, 6);
            col.addView(bar, lp);
        }
        String said = row.value.getText().toString();
        explain(row.view, () -> show(start("space", "storage", warn != null ? "Pouco espaço" : "Espaço", "O que a montagem ocupa: o .nup que ela importa e o pacote que ela faz, uma "
                + "estimativa. Um aviso nunca impede a montagem: ela confere o espaço antes de importar.", said), keys(yKey(), new String[] {"B", "Voltar"})));
    }

    // ---- The quiet ways, each with its reason ----

    /** A página tem o Montar assim mesmo: a versão não tem receita, e nenhum emulador a abre */
    private boolean assimMesmo() {
        return chosenVersionState() == LibraryScanner.VersionState.UNSUPPORTED && !fileGone()
                && (app.forja.core.OutraVersao.emTeste(titleId) || !reserva());   // com o emulador, a versão sem receita abre por ele
    }
    private void quiet(boolean building, boolean nupBase) {
        boolean unsupported = assimMesmo();
        boolean any = unsupported && !building && probing == null && probingDlc == 0 || nupBase || PackImportUi.offered(title);
        if (!any) return;
        section("Mais opções");
        if (unsupported && !building && probing == null && probingDlc == 0 && title.status != LibraryScanner.Status.READY) quietWay(app.forja.core.OutraVersao.emTeste(titleId) ? "Montar esta versão, em teste" : "Montar assim mesmo", "O jogo pode não abrir, pode fechar sozinho ou pode desenhar partes erradas. Pergunta "
                + "antes. Os arquivos do jogo e os saves ficam como estão.", v -> startBuild(), "build");
        if (nupBase) {
            View again = quietWay("Importar de novo…", "Refaz o .nup com os seus arquivos do jogo, com a atualização e a DLC escolhidas acima. Pergunta antes e diz o que apaga e o que mantém.",
                    v -> importAgain(a, Library.now(), title, companion, this::refresh), "pack-in");
            again.setEnabled(!building && probingDlc == 0);
        }
        // Import pack… before the first build (GitHub issue #44): a pack made on a PC or exported from another phone goes where this Build would put its own
        // (PackImportUi). A built game has it on its page's Files area (upstream's PackUi)
        if (PackImportUi.offered(title)) {
            View imp = quietWay("Importar pacote…", "Um pacote feito no computador ou exportado de outro aparelho, em vez de montar aqui.",
                    v -> PackImportUi.offer(a, Library.now(), title, chosenUpdate), "pack-in");
            imp.setEnabled(!building && probing == null && probingDlc == 0);
        }
    }

    /** A quiet button with its reason under it, as one focusable row */
    private View quietWay(String label, String why, View.OnClickListener l, String icon) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(PUi.dp(a, 12), PUi.dp(a, 8), PUi.dp(a, 12), PUi.dp(a, 8));   // the text where the cards' starts, clear of the focus ring
        r.setBackground(ThemeParts.pressable(a, ThemeParts.Part.ROW, Color.TRANSPARENT, PUi.dp(a, 12), 0, 0));
        r.setFocusable(true);
        r.setClickable(true);
        r.setOnClickListener(Haptics.on(Haptics.Word.TICK, l));
        TextView t = PUi.text(a, label, 15, R.color.pn_accent, 700);
        r.addView(t);
        TextView w = PUi.small(a, why);
        PUi.add(r, w, 2);
        r.setContentDescription(label + ". " + why);
        PUi.add(box, r, 6);
        // (a label with an ellipsis: a step that asks or picks first)
        explain(r, () -> show(start("way:" + label, icon, label.replace("…", ""), why, null), keys(new String[] {"A", label.replace("…", "")}, yKey(), new String[] {"B", "Voltar"})));
        return r;
    }

    // ---- The second screen ----

    private void explain(View v, Runnable r) {
        explains.put(v, r);
        View.OnFocusChangeListener was = v.getOnFocusChangeListener();
        v.setOnFocusChangeListener((x, f) -> { if (was != null) was.onFocusChange(x, f); if (f) r.run(); });
        v.setOnTouchListener((x, ev) -> { if (ev.getActionMasked() == android.view.MotionEvent.ACTION_UP) r.run(); return false; });
    }

    /** GamePage: what the focus is on, when it is in the Build area: its card or row explained; false when it is none of them */
    boolean explain(View now) {
        for (View v = now; v != null && v != box; v = v.getParent() instanceof View ? (View) v.getParent() : null) {
            Runnable r = explains.get(v);
            if (r != null) { r.run(); return true; }
        }
        return false;
    }

    /** The page's yellow button, explained: what Build makes from what, where and how long */
    void explainPrimary() {
        Primary p = primary();
        if (p == null || title == null) return;
        BottomScreen.Explain e = start("primary", "build", p.label, p.enabled ? (p.label.equals("Montar") || p.label.equals("Pôr na fila")
                ? (isDirectBuild() ? "Lê os seus arquivos NSP/XCI direto (sem cópia .nup) e monta o jogo. Deixe os arquivos originais onde estão. "
                        + "Continua em segundo plano e com a tela apagada."
                        : title.base != null && title.base.plainNsp ? "Monta o jogo com este NSP sem criptografia como está, sem cópia. Deixe o arquivo onde está. "
                        + "Continua em segundo plano e com a tela apagada."
                        : "Faz um arquivo .nup com estes arquivos e depois monta o jogo. Continua em segundo plano e com a tela apagada.") : p.line) : p.line, null);
        e.rows = new ArrayList<>();
        if (title.base != null) e.rows.add(new CharSequence[] {"Base", title.base.isDirect() ? "NSP/XCI direto" : title.base.isDump() ? "Pasta de cópia" : title.base.plainNsp ? "NSP sem criptografia" : title.base.isNup() ? ".nup" : versionText(title.base.version)});
        if (chosenUpdate != null) e.rows.add(new CharSequence[] {"Atualização", versionWords(chosenUpdate.version)});
        int dlcs = dlcIn();
        if (dlcs > 0) e.rows.add(new CharSequence[] {"DLC", dlcs == 1 ? "1" : String.valueOf(dlcs)});
        if (companion != null) e.rows.add(new CharSequence[] {"Segunda tela", installCompanion ? "Instala depois da montagem" : "Não instalado"});
        if (!unknown() && p.enabled) e.rows.add(new CharSequence[] {"Tempo", estimate().words()});
        show(e, keys(p.enabled ? new String[] {"A", p.label} : null, new String[] {"B", "Voltar"}, new String[] {"L", ""}, new String[] {"R", "Áreas"}));
    }

    private void afterPnkImported() {
        Runnable pageAgain = again != null ? again : GamePage.again();
        if (pageAgain != null && !a.isFinishing() && !a.isDestroyed()) {
            pageAgain.run();
        } else {
            refresh();
        }
    }

    private static boolean feedEntryChanged(dev.peanuts.build.PnkFeedClient.FeedEntry oldEntry,
            dev.peanuts.build.PnkFeedClient.FeedEntry newEntry) {
        if (oldEntry == null && newEntry == null) return false;
        if (oldEntry == null || newEntry == null) return true;
        return !java.util.Objects.equals(oldEntry.version, newEntry.version)
                || oldEntry.impact != newEntry.impact
                || oldEntry.compatible != newEntry.compatible;
    }

    private void explainLive() {
        BuildSteps.Now n = BuildSteps.now(a);
        String step = n == null || n.stage < 0 ? "Iniciando" : BuildSteps.NAMES[n.stage];
        BottomScreen.Explain e = start("live", "build", "Montando", step + ". Continua com a tela apagada e mesmo se você sair do app. Parar guarda o que já foi feito.", null);
        if (n != null) {
            e.rows = new ArrayList<>();
            e.rows.add(new CharSequence[] {"Pronto", n.percent + " %"});
            String left = BuildTime.leftWords(n.left);
            if (!left.isEmpty()) e.rows.add(new CharSequence[] {"Esquerda", left.replace(" restantes", "")});
        }
        show(e, keys(new String[] {"A", "Parar"}, new String[] {"B", "Voltar"}));
    }

    private String[] yKey() {
        if (title != null && title.status == LibraryScanner.Status.READY) return new String[] {"Y", "Jogar"};
        Primary p = primary();
        return p != null && p.enabled ? new String[] {"Y", p.label} : null;
    }

    private BottomScreen.Explain start(Object key, String icon, String head, String text, CharSequence value) {
        BottomScreen.Explain e = new BottomScreen.Explain();
        e.key = "build:" + titleId + ":" + key;
        e.icon = icon;
        e.title = head;
        e.place = "Build, " + name;
        e.text = text == null ? "" : text;
        e.value = value;
        return e;
    }

    private static List<String[]> keys(String[]... k) {
        List<String[]> out = new ArrayList<>();
        for (String[] x : k) if (x != null) out.add(x);
        return out;
    }

    private void show(BottomScreen.Explain e, List<String[]> keys) {
        e.keys = keys;
        BottomScreen.explain(a, e);
    }

    // ---- Import again (dev.peanuts.build.Reimport) ----

    /**
     * What an import again of this title would do, from the last scan: the packages inside its .nup (the scan lists them under the title with the .nup as their
     * file), the dumps found for it (the base's originals, the updates and DLC that are files of their own, the DLC added here), the update picked here, the
     * folders the library reads and the free space where the .nup is. No file is read here
     */
    static Reimport.Plan plan(Activity a, LibraryScanner.Title t) {
        List<Reimport.Part> inside = new ArrayList<>(), found = new ArrayList<>();
        for (LibraryScanner.Source s : t.originals) found.add(new Reimport.Part(Reimport.BASE, s.titleId, s.version, s.file));
        for (LibraryScanner.Source s : t.updates) (s.needsImport() ? found : inside).add(new Reimport.Part(Reimport.UPDATE, s.titleId, s.version, s.needsImport() ? s.file : null));
        for (LibraryScanner.Source s : t.dlcs) (s.needsImport() ? found : inside).add(new Reimport.Part(Reimport.DLC, s.titleId, s.version, s.needsImport() ? s.file : null));
        for (String d : PeanutsPrefs.chosenDlc(a, t.titleId)) {
            File f = new File(d);
            boolean known = false;
            for (LibraryScanner.Source s : t.dlcs) if (s.file.equals(f)) known = true;
            if (!known && f.isFile()) found.add(new Reimport.Part(Reimport.DLC, "", 0, f));
        }
        String picked = PeanutsPrefs.chosenUpdate(a, t.titleId);
        File nup = t.base.file;
        return Reimport.plan(nup, inside, found, picked == null ? null : new File(picked), choice(a, t), PeanutsPrefs.roots(a), SpaceEstimate.freeBytes(nup.getParentFile()));
    }

    /** Whether the library found add-on content for this title as a file of its own (not only inside its .nup): what an import again would add */
    static boolean dlcFound(LibraryScanner.Title t) {
        for (LibraryScanner.Source s : t.dlcs) if (s.needsImport() && s.file.isFile()) return true;
        return false;
    }

    /**
     * Import again, from the Build area or a stopped build's button: says what is missing and does nothing; else asks (what is deleted, what is kept, what was
     * found), or, when the new file does not fit beside the old one, says how much is needed and offers deleting the old one first as a second question with
     * its risk. started runs when the build was accepted
     */
    static void importAgain(Activity a, Library lib, LibraryScanner.Title t, CompanionPort.Item companion, Runnable started) { importAgain(a, lib, t, companion, started, null, false); }

    /** named: what the cover's "update found" question named, when the player said Build there (Library.askFound). The checks stay; the confirmation does not
     *  come twice when the plan takes just that (UpdateFound.takesWhatItNamed), and comes when it takes another update (the newest file beside the .nup, one the
     *  profile does not know, or the one picked on the game's page: found in review). anyway: the player said Build anyway to its version */
    static void importAgain(Activity a, Library lib, LibraryScanner.Title t, CompanionPort.Item companion, Runnable started, UpdateFound.Found named, boolean anyway) {
        View anchor = a.getWindow().getDecorView();
        if (t == null || t.base == null || !t.base.canReimport() || lib == null) return;
        if (lib.building(t.titleId)) { Haptics.play(anchor, Haptics.Word.REJECT); Toasts.makeText(a, "Montando agora: Montagens mostra o andamento.", Toast.LENGTH_LONG).show(); return; }
        Reimport.Plan p = plan(a, t);
        if (p.missing != null) { Haptics.play(anchor, Haptics.Word.REJECT); new Sheet(a).setTitle("Importar de novo").setMessage(p.missing).setPositiveButton("OK", null).show(); return; }
        if (p.lowSpace()) {
            Haptics.play(anchor, Haptics.Word.REJECT);
            AlertDialog.Builder b = new Sheet(a).setTitle("Espaço insuficiente").setMessage(Reimport.lowSpace(p)).setNegativeButton("Fechar", null);
            if (p.fitsWithoutOld()) b.setNeutralButton("Apagar o arquivo antigo antes…", (d, w) -> PUi.confirmDanger(a, "Apagar o arquivo antigo do jogo antes?", Reimport.deleteFirst(p, t.name),
                    "Apagar e importar", () -> startImport(a, lib, t, companion, p, true, anyway, started)));
            b.show();
            return;
        }
        long had = -1;   // the update the .nup holds (as Reimport.plan takes it)
        for (LibraryScanner.Source s : t.updates) if (!s.needsImport()) had = Math.max(had, s.version);
        if (UpdateFound.takesWhatItNamed(named, had, p.update != null ? p.updateVersion : -1)) { startImport(a, lib, t, companion, p, false, anyway, started); return; }
        PUi.confirmDanger(a, "Importar de novo?", Reimport.confirm(p, t.name), "Importar de novo", () -> startImport(a, lib, t, companion, p, false, anyway, started));
    }

    /** The plan to the pipeline, after the player said yes: the stored choices (the companion's switch), the plan's dumps, and the .nup to replace.
     *  Returns why it could not start, or null */
    static String reimport(Activity a, Library lib, LibraryScanner.Title t, CompanionPort.Item companion, Reimport.Plan p, boolean deleteOldFirst, boolean anyway) {
        State s = resumeState(a, t, companion);
        s.base = p.base; s.needsImport = true;
        s.update = p.update; s.updateVersion = p.updateVersion;
        s.dlcs.clear(); s.dlcs.addAll(p.dlcs);
        s.take = p.take;
        s.buildAnyway = anyway;
        s.replaceNup = p.nup; s.deleteOldFirst = deleteOldFirst;
        s.nup = p.nup;
        return lib.startBuild(s);
    }

    private static void startImport(Activity a, Library lib, LibraryScanner.Title t, CompanionPort.Item companion, Reimport.Plan p, boolean deleteOldFirst, boolean anyway, Runnable started) {
        View anchor = a.getWindow().getDecorView();
        String why = reimport(a, lib, t, companion, p, deleteOldFirst, anyway);
        if (why != null) { Haptics.play(anchor, Haptics.Word.REJECT); new Sheet(a).setTitle("Importar de novo").setMessage(why).setPositiveButton("OK", null).show(); return; }
        if (lib.building(t.titleId) || Library.queued(t.titleId) != null) { Haptics.play(anchor, Haptics.Word.HEAVY); if (started != null) started.run(); }   // accepted (a refusal by the pipeline says so in its own dialog)
    }

    private static String size(long bytes) { return bytes >= 1 << 20 ? String.format(Locale.US, "%.1f MB", bytes / 1048576.0) : String.format(Locale.US, "%.0f KB", bytes / 1024.0); }

    /**
     * The version state of whichever file is actually chosen right now (found in review): {@code title.versionState} (LibraryScanner) is computed from
     * {@code title.version()}, the newest update found on disk, not the file the player picked with Choose another, which can be an older or an unlisted
     * file. Computed live each time, so a pick needs no extra step to stay current. UNKNOWN when there is no profile build data to compare against (never
     * blocks or warns)
     */
    private LibraryScanner.VersionState chosenVersionState() {
        if (title == null || title.supportedBuilds.isEmpty()) return LibraryScanner.VersionState.UNKNOWN;
        long have = chosenUpdate != null ? chosenUpdate.version : LibraryScanner.baseVersion(title);
        if (have < 0) return LibraryScanner.VersionState.UNKNOWN;
        if (!title.supportedBuilds.containsKey(have)) return LibraryScanner.VersionState.UNSUPPORTED;
        return have == title.recommendedVersion ? LibraryScanner.VersionState.RECOMMENDED : LibraryScanner.VersionState.SUPPORTED_OTHER;
    }

    /** The profile's builds in words ("1.0.0, 1.0.1 or 1.2.1 (recommended)"), for the Update card and the "Build anyway" question */
    private String supportedShortText() {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<Long, String> e : title.supportedBuilds.entrySet()) {
            String d = e.getValue() != null ? e.getValue() : versionText(e.getKey());
            parts.add(d + (e.getKey() == title.recommendedVersion ? " (recommended)" : ""));
        }
        return parts.isEmpty() ? "nada conhecido" : String.join(", ", parts);
    }

    /** "1.0.3" when the profile names the version, else "v5" */
    private String versionWords(long v) {
        String d = title == null ? null : title.profileBuilds.get(v);
        if (d == null && title != null) d = title.supportedBuilds.get(v);
        return d != null && !d.isEmpty() ? d : versionText(v);
    }

    /** The state the pipeline gets, from the area's choices as they are now */
    State state() { return stateOf(title, chosenUpdate, choice(a, title), extraDlc, companion, installCompanion); }

    /** The state of a title with these choices: the area's (state) or the stored ones (resumeState) */
    private static State stateOf(LibraryScanner.Title t, LibraryScanner.Source chosenUpdate, FileChoice choice, Iterable<File> extraDlc, CompanionPort.Item companion, boolean installCompanion) {
        State s = new State();
        s.titleId = t.titleId; s.name = t.name;
        s.base = t.base == null ? null : t.base.file; s.needsImport = t.base != null && t.base.needsImport(); s.baseVersion = t.base == null ? 0 : t.base.version;
        s.plainNsp = t.base != null && t.base.plainNsp;
        if (chosenUpdate != null && chosenUpdate.needsImport()) { s.update = chosenUpdate.file; s.updateVersion = chosenUpdate.version; }
        // the update the card shows, whatever else the files hold; every one when its version is not known, or the .nup that is there is used as it is
        s.take = new FileChoice(chosenUpdate == null ? choice.update == FileChoice.NONE ? FileChoice.NONE : FileChoice.ANY
                : s.update != null && chosenUpdate.version > 0 ? chosenUpdate.version : FileChoice.ANY, choice.without);
        for (LibraryScanner.Source d : t.dlcs) if (d.needsImport() && choice.dlc(d.titleId) && !s.dlcs.contains(d.file)) s.dlcs.add(d.file);
        if (t.base == null || !t.base.plainNsp) for (File f : extraDlc) {
            boolean scanned = false;   // a file added here that the scan knows: in above, unless all of its DLC are left out
            for (LibraryScanner.Source d : t.dlcs) scanned |= d.file.equals(f);
            if (f.isFile() && !scanned && !s.dlcs.contains(f)) s.dlcs.add(f);
        }
        s.home = t.home; s.launch = t.launch;
        if (s.home != null) s.nup = s.needsImport ? new File(s.home, s.home.getName() + ".nup") : s.launch;
        s.companionRoot = t.companionRoot();
        if (companion != null && installCompanion) { s.companionPackage = companion.packageName; s.companionVersion = companion.version; s.installCompanion = true; s.companionItem = companion; }
        return s;
    }

    /** The update the page starts with ({@link LibraryScanner#update}) */
    private static LibraryScanner.Source chosenOf(Activity a, LibraryScanner.Title t) { return LibraryScanner.update(a, t); }

    /**
     * The same {@link State} {@link #state()} would build, rebuilt from a title and its stored choices (PeanutsPrefs) with no page open: Build all, a stopped
     * build's Resume and Try anyway, the control interface. The job itself resumes on its own (Prepare's job.json path); this only has to make the same request
     */
    static State resumeState(Activity a, LibraryScanner.Title t, CompanionPort.Item companion) {
        List<File> dlc = new ArrayList<>();
        for (String p : PeanutsPrefs.chosenDlc(a, t.titleId)) dlc.add(new File(p));
        State s = stateOf(t, chosenOf(a, t), choice(a, t), dlc, companion, companion != null && PeanutsPrefs.installCompanion(a, t.titleId));
        // buildAnyway stays false: a job that already needed it is already marked tryAnyway in its own job.json (Prepare.run0 reads that, not this request's
        // consent, once a job exists), and a job that never needed it does not care
        return s;
    }

    private void pickBuildFolder() {
        Library lib = Library.now();
        if (lib != null && lib.building(titleId)) return;
        List<String> dirs = PeanutsPrefs.buildDirs(a);
        CharSequence[] labels = new CharSequence[dirs.size() + 1];
        String padrao = PeanutsPrefs.buildDir(a);
        labels[0] = padrao != null ? "Padrão: " + padrao : app.forja.core.Lugar.cartao(app.forja.tela.PastasDeJogos.montados(a)) == null ? "Memória do aparelho" : "Cartão SD";
        for (int i = 0; i < dirs.size(); i++) labels[i + 1] = dirs.get(i);
        String chosen = PeanutsPrefs.chosenBuildDir(a, titleId);
        new Sheet(a).setTitle("Destino da montagem").setSingleChoiceItems(labels, dirs.indexOf(chosen) + 1, (d, w) -> {
            d.dismiss();
            chooseBuildFolder(w == 0 ? null : dirs.get(w - 1));
        }).setPositiveButton("Adicionar pasta…", (d, w) -> LibrarySettings.addBuildFolder(a)).setNegativeButton("Cancelar", null).show();
    }

    void chooseBuildFolder(String path) {
        PeanutsPrefs.chosenBuildDir(a, titleId, path);
        refresh();
    }

    /**
     * Build, or Build anyway: for an UNSUPPORTED version (P1) this always asks first (Prepare never relaxes the check on its own any more, so without this
     * question the build would just stop and ask again from its stopped card)
     */
    private void startBuild() { if (!dev.peanuts.app.DriverDoForja.antesDeMontar(a, title == null ? name : title.name, this::startBuildNow)) startBuildNow(); }

    private void startBuildNow() {
        if (title == null || probing != null || probingDlc > 0) return;   // probing: the picked update or DLC is still being read
        if (chosenVersionState() == LibraryScanner.VersionState.UNSUPPORTED && app.forja.core.OutraVersao.emTeste(titleId)) {
            String v = versionText(chosenUpdate != null ? chosenUpdate.version : LibraryScanner.baseVersion(title));
            new Sheet(a).setTitle("Montar a versão " + v + "?").setMessage("Ela está em teste. O app monta esta versão por um caminho próprio, com os shaders dela, e o jogo roda a 30 quadros, como no console. A versão " + supportedShortText()
                    + " continua como sempre foi.\n\nA primeira montagem é mais lenta. O jogo ainda pode não abrir. Os arquivos do jogo e os saves não mudam. Se a montagem parar, toque em Compartilhar relatório da montagem.")
                    .setPositiveButton("Montar", (d, w) -> doStartBuild(true)).setNegativeButton("Agora não", null).show();
        } else if (chosenVersionState() == LibraryScanner.VersionState.UNSUPPORTED) {
            PUi.confirmDanger(a, "Montar assim mesmo?", "Versão " + versionText(chosenUpdate != null ? chosenUpdate.version : LibraryScanner.baseVersion(title))
                            + " não foi testada. Esta versão do app aceita " + supportedShortText() + ". A montagem segue sem essa conferência, então o jogo pode não abrir, "
                            + "pode fechar sozinho ou desenhar partes erradas, e a primeira montagem é mais lenta porque olha todos os shaders. Os arquivos do jogo e os saves não mudam.",
                    "Montar assim mesmo", () -> doStartBuild(true));
        } else doStartBuild(false);
    }

    private void doStartBuild(boolean anyway) {
        View anchor = box != null ? box : a.getWindow().getDecorView();
        Library lib = Library.now();
        if (lib == null) return;
        if (title.status != LibraryScanner.Status.READY && differs(a, title)) {   // the .nup that is there does not hold what was chosen (Rebuild keeps a built game's: Import again is its own step)
            importAgain(a, lib, title, companion, () -> { toTop = true; refresh(); }, null, anyway);
            return;
        }
        State s = state();
        s.buildAnyway = anyway;
        if (s.base == null) { Haptics.play(anchor, Haptics.Word.REJECT); Toasts.makeText(a, "Nenhum jogo base encontrado", Toast.LENGTH_SHORT).show(); return; }
        if (s.home == null) { Haptics.play(anchor, Haptics.Word.REJECT); Toasts.makeText(a, "Primeiro defina a pasta dos jogos em Ajustes › Biblioteca", Toast.LENGTH_LONG).show(); return; }
        String why = lib.startBuild(s);
        if (why != null) { Haptics.play(anchor, Haptics.Word.REJECT); new Sheet(a).setTitle("Montar").setMessage(why).setPositiveButton("OK", null).show(); return; }
        if (lib.building(titleId) || Library.queued(titleId) != null) { Haptics.play(anchor, Haptics.Word.HEAVY); toTop = true; refresh(); }   // accepted or queued: the area shows its progress or its place
    }

    /** A picked file (LibrarySettings.result) for the Update and DLC cards */
    void picked(int request, File f) {
        if (title == null || title.base != null && title.base.plainNsp) return;
        if (request == REQ_UPDATE) {
            LibraryScanner.Source hit = null;
            for (LibraryScanner.Source u : title.updates) if (u.file.equals(f)) hit = u;
            if (hit == null) {
                // a file the scan did not see: the native importer reads its headers (and may load the keys first), seconds on an SD card, so off the main thread
                probing = f;
                new Thread(() -> {
                    LibraryScanner.Source h = null;
                    List<String> updatesOf = new ArrayList<>();
                    for (LibraryScanner.Source s : new LibraryScanner(a).probe(f)) if (s.kind == LibraryScanner.UPDATE) { updatesOf.add(s.appId); if (s.appId.equalsIgnoreCase(titleId)) h = s; }
                    String wrong = FileChoice.otherGames(f.getName(), name, titleId, updatesOf);   // another title's update (#2816): not taken, and the choice before it stays
                    LibraryScanner.Source found = h != null ? h : new LibraryScanner.Source(f, LibraryScanner.UPDATE, titleId, titleId, 0, "", "");
                    a.runOnUiThread(() -> {
                        if (wrong != null) {
                            if (!f.equals(probing)) return;   // another file was picked meanwhile
                            probing = null;
                            choiceChanged();
                            if (a.isFinishing() || a.isDestroyed()) return;
                            Haptics.play(a.getWindow().getDecorView(), Haptics.Word.REJECT);
                            new Sheet(a).setTitle("Atualização").setMessage(wrong).setPositiveButton("OK", null).show();
                            return;
                        }
                        LibraryScanner.Source known = null;   // the same file picked twice while it was read: one entry
                        for (LibraryScanner.Source u : title.updates) if (u.file.equals(f)) known = u;
                        if (known == null) { title.updates.add(found); title.updates.sort((x, y) -> Long.compare(y.version, x.version)); }
                        if (!f.equals(probing)) return;   // another file was picked meanwhile
                        probing = null;
                        chosenUpdate = known != null ? known : found;
                        takePicked(f, chosenUpdate.version);
                        choiceChanged();   // the area again, when it still shows
                    });
                }, "peanuts-probe").start();
            } else {
                probing = null;
                chosenUpdate = hit;
                takePicked(f, hit.version);
                choiceChanged();
                return;
            }
        } else if (request == REQ_DLC) {
            if (!dev.peanuts.build.BuildRequest.isDlcFile(f)) {
                Toasts.makeText(a, "Escolha um arquivo de DLC (.nsp, .nsz, .xci ou .xcz). Arquivo não aceito: " + f.getName(), Toast.LENGTH_LONG).show();
                return;
            }
            if (extraDlc.contains(f)) { refresh(); return; }
            boolean knownDlc = false;
            for (LibraryScanner.Source d : title.dlcs) if (d.file.equals(f)) { knownDlc = true; break; }
            if (knownDlc) {
                extraDlc.add(f);
                saveDlc();
                choiceChanged();
                return;
            }
            // a DLC file outside the scanned folders: read its headers off the main thread so wrong-title or non-DLC files are refused immediately
            probingDlc++;
            new Thread(() -> {
                List<LibraryScanner.Source> probed;
                try {
                    probed = new LibraryScanner(a).probe(f);
                } catch (RuntimeException e) {
                    probed = java.util.Collections.emptyList();
                }
                List<String> dlcsOf = new ArrayList<>();
                boolean hasBase = false, hasUpdate = false;
                for (LibraryScanner.Source s : probed) {
                    if (s.size < 0) continue;   // not read (no keys, a damaged file): only guessed from the title ID in its name, often the game's own. The build says what is wrong
                    if (s.kind == LibraryScanner.DLC) dlcsOf.add(s.appId);
                    else if (s.kind == LibraryScanner.BASE) hasBase = true;
                    else if (s.kind == LibraryScanner.UPDATE) hasUpdate = true;
                }
                String wrong = FileChoice.otherGamesDlc(f.getName(), name, titleId, dlcsOf);
                if (wrong == null && dlcsOf.isEmpty()) {
                    String actual = hasBase && hasUpdate ? "um jogo base e uma atualização" : hasBase ? "um jogo base" : hasUpdate ? "uma atualização" : null;
                    wrong = FileChoice.notDlcFile(f.getName(), actual, name + " (" + titleId + ")");
                }
                String refuse = wrong;
                a.runOnUiThread(() -> {
                    probingDlc = Math.max(0, probingDlc - 1);
                    if (refuse != null) {
                        choiceChanged();
                        if (a.isFinishing() || a.isDestroyed()) return;
                        Haptics.play(a.getWindow().getDecorView(), Haptics.Word.REJECT);
                        new Sheet(a).setTitle("DLC").setMessage(refuse).setPositiveButton("OK", null).show();
                        return;
                    }
                    if (!extraDlc.contains(f)) extraDlc.add(f);
                    saveDlc();
                    choiceChanged();
                });
            }, "peanuts-probe-dlc").start();
        }
        refresh();
    }

    /** The update file the player picked, kept as this game's choice: the file and the version read from it (0, not read: whichever update it holds) */
    private void takePicked(File f, long version) {
        PeanutsPrefs.chosenUpdate(a, titleId, f.getPath());
        PeanutsPrefs.takeUpdate(a, titleId, version > 0 ? version : FileChoice.ANY);
    }

    /** The game's files on a page of a game without a build (Files): Import pack and the home screen shortcut */
    void filesArea(LinearLayout body) {
        LinearLayout list = PUi.add(body, PUi.listCard(a), 4);
        if (title != null && PackImportUi.offered(title)) {
            PUi.Setting imp = new PUi.Setting(a, "📲", "Importar pacote…", Haptics.on(Haptics.Word.TICK, v -> PackImportUi.offer(a, Library.now(), title, chosenUpdate)))
                    .value("Um .zip ou uma pasta de pacote feita em outro lugar").chevron(a);
            tile(imp, "pack-in");
            list.addView(imp.view);
        }
        // Launcher support (owner request, LAUNCHERS.md): a pinned shortcut that starts this title through FrontendLaunch's title_id path; a game not yet
        // built opens Home with it instead
        if (dev.peanuts.launch.GameShortcuts.supported(a)) {
            PUi.Setting pin = new PUi.Setting(a, "🏠", "Pôr na tela inicial", Haptics.on(Haptics.Word.CLICK, v -> addToHomeScreen())).value("Um atalho que abre este jogo").chevron(a);
            tile(pin, "shortcut");
            list.addView(pin.view);
        }
        if (list.getChildCount() == 0) list.addView(PUi.small(a, "Os arquivos dele aparecem aqui depois de montado."));
        Haptics.watch(body);
    }

    /** Help on a page of a game without a build: the build log */
    void helpArea(LinearLayout body) {
        LinearLayout list = PUi.add(body, PUi.listCard(a), 4);
        PUi.Setting log = new PUi.Setting(a, "📨", "Compartilhar relatório da montagem", Haptics.on(Haptics.Word.TICK, v -> BuildLogUi.shareLog(a, titleId, name, null, null)))
                .value("A montagem mais recente deste jogo, para enviar num relato de problema").chevron(a);
        tile(log, "log");
        list.addView(log.view);
        PUi.Setting id = new PUi.Setting(a, "ℹ️", "ID do título", null).value(titleId);
        tile(id, "info");
        list.addView(id.view);
        Haptics.watch(body);
    }

    /**
     * Add to home screen (owner request, LAUNCHERS.md): pins a shortcut for this exact title ID, with the library's own cover art as its icon. The icon file is
     * read off the UI thread; GameShortcuts.pin only ever receives this title's own titleId and name, never a path
     */
    private void addToHomeScreen() {
        if (title == null) return;
        LibraryScanner.Title t = title;
        new Thread(() -> {
            File f = LibraryScanner.icon(a, t);
            Bitmap cover = f == null ? null : BitmapFactory.decodeFile(f.getPath());
            a.runOnUiThread(() -> dev.peanuts.launch.GameShortcuts.pin(a, t.titleId, t.name, cover));
        }, "peanuts-shortcut").start();
    }

    /** Keys or firmware landed (LibrarySettings.keysLanded, fontsLanded): the area and the page's button follow */
    void keysChanged() { refresh(); }

    private void saveDlc() {
        List<String> l = new ArrayList<>();
        for (File f : extraDlc) l.add(f.getPath());
        PeanutsPrefs.chosenDlc(a, titleId, l);
    }

    /** An imported pack made the game ready: the area of its page shows it built (PackImportUi) */
    static void closeIfOpen(String titleId) {
        GameSheet s = current;
        if (s == null || !s.titleId.equalsIgnoreCase(titleId)) return;
        try { s.refresh(); } catch (RuntimeException e) { /* its activity is gone */ }
    }

    /** The title of the Build area that shows, null when none does (dev.peanuts.ctl's status file) */
    static String openTitle() { GameSheet s = current; return s == null || s.box == null || !s.box.isAttachedToWindow() ? null : s.titleId; }

    /** The update a build without the page uses (as {@link #resumeState} picks it): the one chosen earlier, else the newest found; null when the title has none */
    static LibraryScanner.Source storedUpdate(Activity a, LibraryScanner.Title t) { return chosenOf(a, t); }

    /**
     * Whether Build would ask "Build anyway?" for this title with no page open: the version of {@link #storedUpdate} (else the base's) is not one of the
     * profile's builds. The same rule as {@link #chosenVersionState}, from the stored choices.
     */
    static boolean wouldAsk(Activity a, LibraryScanner.Title t) {
        if (t.supportedBuilds.isEmpty()) return false;
        LibraryScanner.Source chosen = storedUpdate(a, t);
        long have = chosen != null ? chosen.version : LibraryScanner.baseVersion(t);
        return have >= 0 && !t.supportedBuilds.containsKey(have);   // a version not read: UNKNOWN there, so no question here
    }

    private static String versionText(long v) { return v == 0 ? "v0" : (v & 0xFFFF) == 0 ? "v" + (v >> 16) : "v" + v; }
}
