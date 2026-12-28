package dev.peanuts.app;

import android.os.StatFs;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Whether a picked folder is a dump this APK can prepare: a Switch 2 dump folder (scripts/pack_dump.py's layout: base/, updates/&lt;version&gt;/, dlc/) or a .nup
 * (NUP.md), with the base alone, an update alone or both (DumpLayout.find), of one of the APK's games (Profile) with one of its profile's builds (game.tsv build
 * rows, Profile.buildMap), checked by the NSO build IDs of the version's modules; then the free space beside it. Reads a few headers only; a refusal says why in
 * a sentence the user can act on.
 */
final class DumpCheck {
    /** Free space the job needs beyond the dump (ONDEVICE.md "Storage": a peak of about 1.5 GB, with the library briefly twice) */
    static final long NEED_BYTES = 2048L << 20;

    static final class Result {
        File dump, work;
        String titleId, error;
        long version;               // the update's version (updates/<version>)
        long build = -1;            // the profile's build (its build row's version) the version's code is: another number when the dump keeps that build under another version
        Map<String, String> buildIds = new LinkedHashMap<>();   // module → its NSO build ID (32 hex digits)
        int dlc;
        int program;                // n > 0: the program of the .nup this is of (checkProgram), 0 the game's own
        long free;
        boolean otherBuild;   // refused only for its build (DumpLayout.Found.otherBuild): Try anyway can prepare it
        boolean untested;     // checked with Try anyway: a build the profile does not list
        String detail = "";   // the technical part of error, for Details

        boolean ok() { return error == null; }
    }

    private DumpCheck() {}

    static Result check(File dump, boolean needFree) { return check(dump, needFree, false); }

    /**
     * A path inside one version of a dump, as the tools take it: a folder's &lt;dump&gt;/updates/&lt;version&gt;/&lt;sub&gt; (base/ for 0), a .nup's
     * &lt;dump&gt;.nup:update/&lt;version&gt;/&lt;sub&gt; (base for 0; NUP.md "Naming a package"); the base's when the version has no such part of its own (DumpLayout)
     */
    static String versionPath(File dump, long version, String sub) { return DumpLayout.path(dump, version, sub); }

    /**
     * program n &gt; 0 of a .nup (NUP.md, Programs) as a job's game: its program ID (the application's title ID + n), the version of its newest package
     * (0 for its base) and its own work folder; an error when the .nup has no package of it or this app has no profile for it
     */
    static Result checkProgram(File dump, int n, boolean needFree) {
        Result r = new Result();
        r.dump = dump;
        r.program = n;
        try {
            Nup.Pkg p = Nup.open(dump).newestOf(n);
            if (p == null) { r.error = "Os arquivos do jogo não têm o programa " + n + "."; return r; }
            r.titleId = String.format(Locale.ROOT, "%016X", (p.titleId & ~0xFFFL) + n);
            r.version = p.kind == Nup.UPDATE ? p.version : 0;
            r.build = r.version;
        } catch (IOException e) {
            r.error = "Não dá para ler os arquivos do jogo."; r.detail = String.valueOf(e.getMessage()); return r;
        }
        if (Profile.of(r.titleId) == null) { r.error = "Este app não tem perfil para o programa " + n + " (" + r.titleId + ")."; return r; }
        r.error = space(r, needFree);
        return r;
    }

    /** a path inside program n's newest package of a .nup, as the tools take it (&lt;dump&gt;.nup:program/n/update/&lt;v&gt;/&lt;sub&gt;); its base's when that package lacks the part */
    static String programPath(File dump, int n, String sub) throws IOException {
        Nup nup = Nup.open(dump);
        Nup.Pkg p = nup.newestOf(n);
        if (p == null) throw new IOException(dump.getName() + " não tem o programa " + n);
        boolean has = sub.startsWith("exefs") ? p.exefsDir != Nup.NONE : sub.startsWith("romfs") ? p.romfsDir != Nup.NONE : true;
        if (!has) { Nup.Pkg b = nup.find("program/" + n + "/base"); if (b != null) p = b; }
        return Nup.spec(dump, p.selector(), sub);
    }

    /** The work folder a dump's job uses: <dump>/../<title ID>-work (the Mac's layout; the pack goes to its android-pack) */
    static File workOf(File dump, String titleId) {
        File parent = dump.getAbsoluteFile().getParentFile();
        return new File(parent != null ? parent : dump, titleId + "-work");
    }

    /** needFree: check the free space too (a fresh job; a resumed one has written most of what it needs already); anyBuild: Try anyway (DumpLayout.find) */
    static Result check(File dump, boolean needFree, boolean anyBuild) {
        Result r = new Result();
        r.dump = dump;
        r.error = check(r, needFree, anyBuild);
        return r;
    }

    /** The dump's layout and builds (DumpLayout.find: the base, an update, or both; the version whose modules are a profile build), then the free space */
    private static String check(Result r, boolean needFree, boolean anyBuild) {
        DumpLayout.Found f = DumpLayout.find(r.dump, anyBuild);
        r.titleId = f.titleId;
        r.otherBuild = f.otherBuild;
        r.untested = f.untested;
        r.detail = f.detail;
        if (f.error != null) return f.error;
        r.version = f.version;
        r.build = f.build;
        for (Map.Entry<String, String> e : f.buildIds.entrySet()) r.buildIds.put(e.getKey(), e.getValue());
        r.dlc = f.dlc;
        return space(r, needFree);
    }

    /** The work folder beside the dump, its free space and its ondevice/ folder (a folder dump and a .nup alike) */
    private static String space(Result r, boolean needFree) {
        File dump = r.dump;
        r.work = workOf(dump, r.titleId);
        File probe = r.work.isDirectory() ? r.work : r.work.getParentFile();
        try {
            r.free = new StatFs(probe.getPath()).getAvailableBytes();
        } catch (IllegalArgumentException e) {
            r.detail = "Não dá para ler o espaço livre de " + probe + ".";   // build text in the player's words (0.1.8)
            return "O app não consegue ver o espaço livre ao lado dos arquivos do jogo. Veja se o acesso a todos os arquivos está ligado para o app.";
        }
        if (needFree && r.free < NEED_BYTES) {
            r.detail = String.format(Locale.ROOT, "%s tem %.2f GB livres; uma montagem precisa de %.1f GB.", probe, r.free / 1073741824.0, NEED_BYTES / 1073741824.0);
            return String.format(Locale.ROOT, "A montagem precisa de %.1f GB livres ao lado dos arquivos do jogo, e há %.2f GB. Libere espaço e tente de novo.",
                    NEED_BYTES / 1073741824.0, r.free / 1073741824.0);
        }
        File od = new File(r.work, "ondevice");
        if (!od.isDirectory() && !od.mkdirs()) {
            r.detail = "Não foi possível criar " + od + ".";
            return "O app não consegue escrever na pasta ao lado dos arquivos do jogo. Veja se o acesso a todos os arquivos está ligado ou leve os arquivos para uma pasta em que o app possa escrever.";
        }
        return null;
    }

    /** An NSO's module (build) ID, 32 bytes at 0x40, as 64 lower-case hex digits */
    static String nsoBuildId(File nso) throws IOException {
        try (RandomAccessFile f = new RandomAccessFile(nso, "r")) {
            byte[] h = new byte[0x60];
            f.readFully(h);
            return nsoBuildId(h, nso.getName());
        }
    }

    /** The same, of an NSO's first 0x60 bytes (a .nup's file: Nup.read) */
    static String nsoBuildId(byte[] h, String name) throws IOException { return BuildCheck.nsoBuildId(h, name); }
}
