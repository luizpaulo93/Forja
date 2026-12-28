package dev.peanuts.build;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Import again: a game's .nup made anew from the dumps it came from, with the update and the add-on content (DLC) found now. Nothing else imports a game a
 * second time: Build and Rebuild use the .nup that is there. This class is the decision and its words, with no Android class (the JVM tests drive it):
 * <ul>
 * <li>{@link #plan}: which dumps go in, or why it cannot be done. Every package inside the old .nup must be found as a dump again (its base, an update at least
 *     as new, each add-on content), so an import never gives the game less than it had unless the player left it out on the game page (FileChoice, issue
 *     #867: {@link #confirm} then says what goes); what is missing is named with the folders that were looked in.</li>
 * <li>the free space: the new file is written beside the old one, which is replaced only when the import is complete, so both are there for a while
 *     ({@link Plan#lowSpace}); deleting the old one first is a second choice with its risk said ({@link #lowSpace}, {@link #deleteFirst}).</li>
 * <li>{@link #confirm}: what is deleted, what is kept and what was found, before anything is done.</li>
 * </ul>
 * {@link BuildService}'s import step does the work ({@link BuildRequest#replaceNup}).
 */
public final class Reimport {
    private Reimport() {}

    public static final int BASE = 0, UPDATE = 1, DLC = 2;

    /** A package inside the .nup (file: null), or a dump found for the game (an NSP or XCI) */
    public static final class Part {
        public final int kind; public final String titleId; public final long version; public final File file;
        public Part(int kind, String titleId, long version, File file) { this.kind = kind; this.titleId = titleId == null ? "" : titleId.toUpperCase(Locale.ROOT); this.version = version; this.file = file; }
    }

    /** What an import again would do; missing != null: nothing, and why */
    public static final class Plan {
        public String missing;
        public File nup, base, update;
        public long updateVersion;
        public final List<File> dlcs = new ArrayList<>();
        /** What goes in from these files, and what the .nup has now and the new one will not, in words */
        public FileChoice take = FileChoice.ALL;
        public final List<String> leaves = new ArrayList<>();
        /** The old file's size, what the new one needs (the dumps' sizes together, as the first import's check counts it) and what is free where it goes */
        public long oldBytes, needBytes, freeBytes;

        /** The new file does not fit beside the old one */
        public boolean lowSpace() { return freeBytes < needBytes; }
        /** It would fit with the old file deleted first */
        public boolean fitsWithoutOld() { return oldBytes >= needBytes - freeBytes; }   // not free + old: an unknown free space is Long.MAX_VALUE

        /** The dumps as the importer takes them, the base first, each file once */
        public List<File> inputs() {
            java.util.LinkedHashSet<File> l = new java.util.LinkedHashSet<>();
            if (base != null) l.add(base);
            if (update != null) l.add(update);
            l.addAll(dlcs);
            return new ArrayList<>(l);
        }
    }

    /**
     * nup: the file to make again; inside: its packages; found: the dumps the library found for the game (and the files the player added in its sheet);
     * chosenUpdate: the update file picked in the sheet (null: the newest found); choice: what the player chose there (update ANY: no version picked); roots:
     * the folders the library reads; freeBytes: free where the .nup is
     */
    public static Plan plan(File nup, List<Part> inside, List<Part> found, File chosenUpdate, FileChoice choice, List<File> roots, long freeBytes) {
        Plan p = new Plan();
        p.nup = nup;
        p.oldBytes = nup == null ? 0 : nup.length();
        p.freeBytes = freeBytes;
        List<String> gone = new ArrayList<>();
        for (Part f : found) if (f.kind == BASE && f.file != null && f.file.isFile() && p.base == null) p.base = f.file;
        if (p.base == null) gone.add("o arquivo do jogo base (.nsp, .nsz, .xci ou .xcz)");
        // the update: the one picked in the sheet, else the newest found; older than the one the .nup has, or none, only when the player chose that
        long had = -1;
        for (Part i : inside) if (i.kind == UPDATE) had = Math.max(had, i.version);
        Part up = null;
        boolean picked = choice.update != FileChoice.ANY;
        for (Part f : found) {
            if (f.kind != UPDATE || f.file == null || !f.file.isFile()) continue;
            if (picked) { if (choice.update(f.version) && (up == null || f.file.equals(chosenUpdate))) up = f; continue; }
            if (chosenUpdate != null && f.file.equals(chosenUpdate)) { up = f; break; }
            if (up == null || f.version > up.version) up = f;
        }
        if (picked && up == null && choice.update != FileChoice.NONE) gone.add("a atualização escolhida na página do jogo (" + version(choice.update) + ")");
        else if (picked) {
            if (up != null) { p.update = up.file; p.updateVersion = up.version; }
            if (had > (up == null ? 0 : up.version)) p.leaves.add("a atualização que o .nup tem (" + version(had) + ")");
        } else if (up == null && had >= 0) gone.add("a atualização que o .nup tem (" + version(had) + ")");
        else if (up != null && had >= 0 && up.version != 0 && up.version < had)
            gone.add("uma atualização tão nova quanto a do .nup (" + version(had) + "; " + up.file.getName() + " is " + version(up.version) + ")");
        else if (up != null) { p.update = up.file; p.updateVersion = up.version; }
        // the add-on content: every one the .nup has, and whatever else was found
        List<String> have = new ArrayList<>();
        for (Part f : found) {
            if (f.kind != DLC || f.file == null || !f.file.isFile() || !choice.dlc(f.titleId)) continue;
            if (!p.dlcs.contains(f.file)) p.dlcs.add(f.file);
            have.add(f.titleId);
        }
        List<String> lost = new ArrayList<>();
        int left = 0;
        for (Part i : inside) if (i.kind == DLC) { if (!choice.dlc(i.titleId)) left++; else if (!have.contains(i.titleId) && !lost.contains(i.titleId)) lost.add(i.titleId); }
        if (left > 0) p.leaves.add(left + " das DLC que o .nup tem");
        p.take = new FileChoice(p.update == null ? choice.update : p.updateVersion > 0 ? p.updateVersion : FileChoice.ANY, choice.without);
        if (!lost.isEmpty()) gone.add(lost.size() + " das DLC que o .nup tem (" + String.join(", ", lost) + ")");
        for (File f : p.inputs()) p.needBytes += f.length();
        if (!gone.isEmpty()) {
            List<String> where = new ArrayList<>();
            if (roots != null) for (File r : roots) where.add(r.getPath());
            p.missing = "Importar de novo faz o .nup com os seus arquivos do jogo, e nem todos foram encontrados. Faltam: " + String.join("; ", gone) + ". Procurado em "
                    + (where.isEmpty() ? "nenhuma pasta (nenhuma definida em Ajustes › Biblioteca)" : String.join(", ", where))
                    + ", até duas pastas para dentro, e nos arquivos adicionados na página do jogo. Ponha os arquivos de volta, ou defina as pastas em Ajustes › Biblioteca, e toque em "
                    + "Importar de novo. Nada foi mudado.";
        }
        return p;
    }

    /** The question before anything is done: what is deleted, what is kept, what was found */
    public static String confirm(Plan p, String name) {
        return "Isto faz de novo o .nup de " + name + " com os seus arquivos do jogo e a DLC encontrada agora, e depois monta o jogo outra vez. Demora cerca de 25 minutos, em segundo plano.\n\n"
                + "Apagado: o .nup de agora (" + size(p.oldBytes) + ", " + p.nup.getPath() + "). Ele só é trocado quando o novo estiver completo: se a "
                + "importação falhar ou for parada, o jogo fica como está.\n\n"
                + "Ficam: os saves, mods e ajustes, e o jogo montado até a nova montagem tomar o lugar.\n\n"
                + (p.leaves.isEmpty() ? "" : "Fica de fora, como você escolheu na página do jogo: " + String.join(", ", p.leaves) + ".\n\n")
                + "Encontrado: " + found(p) + ". Estes arquivos precisam ficar nas pastas até a importação terminar.";
    }

    /** The dumps in words: "the base game (Game.nsp), update v3 (Update.nsp), 2 DLC" */
    public static String found(Plan p) {
        return "o jogo base (" + p.base.getName() + "), " + (p.update == null ? "sem atualização" : "atualização " + version(p.updateVersion) + " (" + p.update.getName() + ")") + ", "
                + (p.dlcs.isEmpty() ? "sem DLC" : p.dlcs.size() + " DLC");
    }

    /** The new file does not fit beside the old one: how much is needed, and the second choice when deleting the old one first makes room */
    public static String lowSpace(Plan p) {
        File dir = p.nup.getParentFile();
        String s = "Importar de novo guarda o .nup antigo até o novo estar completo, então os dois ocupam espaço por um tempo. O novo precisa de cerca de " + size(p.needBytes)
                + " livres em " + (dir == null ? "a pasta dele" : dir.getPath()) + ", e " + size(p.freeBytes) + " livres agora. Libere " + size(p.needBytes - p.freeBytes)
                + " e toque em Importar de novo. Nada foi mudado.";
        if (p.fitsWithoutOld()) s += "\n\nOu apague antes o .nup antigo (" + size(p.oldBytes) + "): aí cabe. O risco: se a importação falhar ou for parada, o "
                + "jogo fica sem .nup e só volta a rodar depois de montado pela página dele.";
        return s;
    }

    /** The second choice's own question: the old file goes before the new one is made */
    public static String deleteFirst(Plan p, String name) {
        return p.nup.getPath() + " (" + size(p.oldBytes) + ") é apagado antes de o novo ser feito. Se a importação falhar ou for parada, " + name + " só volta a rodar "
                + "depois que a montagem pela página dele fizer o .nup de novo. Os saves, mods e ajustes ficam.";
    }

    /** A version as the game sheet writes it: the Switch form when it is one (upper 16 bits = release), else the number */
    static String version(long v) { return v == 0 ? "v0" : (v & 0xFFFF) == 0 ? "v" + (v >> 16) : "v" + v; }

    /** A size in words: "6.2 GB", "310 MB" */
    public static String size(long bytes) {
        if (bytes < 0) bytes = 0;
        if (bytes == Long.MAX_VALUE) return "uma quantidade desconhecida";
        return bytes >= 1L << 30 ? String.format(Locale.US, "%.1f GB", bytes / (double) (1L << 30)) : String.format(Locale.US, "%.0f MB", Math.ceil(bytes / (double) (1L << 20)));
    }
}
