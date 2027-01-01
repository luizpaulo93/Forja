package dev.peanuts.folders;

import android.app.Activity;
import android.content.Context;

import dev.peanuts.PeanutsPrefs;
import dev.peanuts.launch.FrontendFolder;
import dev.peanuts.ui.PUi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Every kind of folder, in the order Settings › Library lists them (issue #546: several of each). The picker's request codes are the ones these folders had
 * before (LibrarySettings: 61 the game folder, 62 the update folder, 68 a build folder), so a picker still open across an app update lands where it did.
 */
public final class FolderKinds {
    private FolderKinds() {}

    private static FolderKind.Hooks libraryHooks(String key, String label) {
        return new FolderKind.Hooks() {
            @Override public void added(Activity a, String path, Runnable done) {
                String why = dev.peanuts.app.DefaultSaves.refuseLibraryDir(a, path, label);
                if (why != null) {
                    FolderKind k = of(key);
                    if (k != null) k.save(a, FolderList.remove(k.list(a), path));
                    PUi.explain(a, "Misturada com a pasta de saves", why, path).setPositiveButton("OK", null).setOnDismissListener(x -> done.run()).show();
                    return;
                }
                done.run();
            }
        };
    }

    public static final FolderKind GAMES = new FolderKind("games", "Pasta de jogos", "Jogos", "folder-games",
            "Arquivos NSP, NSZ, XCI, XCZ, .nup e pastas de cópia",
            "O app mostra todos os jogos dela na tela inicial.",
            "Escolha uma pasta com os seus jogos", 61, 0, false,
            new FolderKind.Store() {
                @Override public List<String> read(android.content.Context c) { return PeanutsPrefs.gameDirs(c); }
                @Override public void write(android.content.Context c, List<String> dirs) { PeanutsPrefs.gameDirs(c, dirs); }
            }, libraryHooks("games", "games"));

    public static final FolderKind ADDONS = new FolderKind("addons", "Pasta de atualizações e DLC", "Atualizações e DLC", "addons",
            "Ligadas aos jogos pelo ID do título",
            "As atualizações e DLC dela são ligadas aos jogos pelo ID do título.",
            "Escolha uma pasta com atualizações ou DLC", 62, 0, false,
            new FolderKind.Store() {
                @Override public List<String> read(android.content.Context c) { return PeanutsPrefs.addonDirs(c); }
                @Override public void write(android.content.Context c, List<String> dirs) { PeanutsPrefs.addonDirs(c, dirs); }
            }, libraryHooks("addons", "add-ons"));

    public static final FolderKind BUILDS = new FolderKind("builds", "Pasta de montagem", "Montagens", "folder-build",
            "Onde ficam as montagens novas, uma pasta para cada jogo",
            "As montagens novas vão para a pasta padrão. A página de um jogo pode escolher outra.",
            "Escolha uma pasta de montagem", 68, 0, true,
            new FolderKind.Store() {
                @Override public List<String> read(android.content.Context c) { return PeanutsPrefs.buildDirs(c); }
                @Override public void write(android.content.Context c, List<String> dirs) { PeanutsPrefs.buildDirs(c, dirs); }
            }, libraryHooks("builds", "builds"));

    /** The saves folder before the store's last write: what Pick another replaced (null: the app's storage), for the copy that follows (SAVES' added) */
    private static String savesBefore;

    /**
     * The Saves folder (issue #1270: PeanutsPrefs.saveDir, dev.peanuts.app.DefaultSaves): one folder, where each game's save goes in a folder named after
     * its title ID, so a sync app such as Syncthing can reach them. Setting it, picking another or turning it off copies every game's save across first (never
     * deleting, and never over a save unasked: two different saves are asked about); a game that runs, a copy that fails, or the old folder out of reach leaves
     * the setting as it was. A game with a save folder of its own (Folders) keeps that one.
     */
    public static final FolderKind SAVES = new FolderKind("saves", "Pasta de saves", "Saves", "folder-saves",
            "Onde fica o save de todos os jogos, para um app de sincronização como o Syncthing",
            "O save de cada jogo fica aqui numa pasta com o ID do título, com o save do aparelho e os dos outros usuários ao lado. Um jogo com pasta de save própria fica com ela.",
            "Escolha a pasta dos seus saves", 76, 1, false,
            new FolderKind.Store() {
                @Override public List<String> read(Context c) {
                    List<String> dirs = new ArrayList<>();
                    String d = PeanutsPrefs.saveDir(c);
                    if (d != null) dirs.add(d);
                    return dirs;
                }
                @Override public void write(Context c, List<String> dirs) {
                    savesBefore = PeanutsPrefs.saveDir(c);
                    PeanutsPrefs.saveDir(c, dirs.isEmpty() ? null : dirs.get(0));
                }
            },
            new FolderKind.Hooks() {
                @Override public void added(Activity a, String path, Runnable done) {
                    String before = savesBefore;
                    String why = dev.peanuts.app.DefaultSaves.refuse(a, path);
                    if (why != null) {
                        PeanutsPrefs.saveDir(a, before);
                        PUi.explain(a, "Não é uma pasta de saves", why, path).setPositiveButton("OK", null).setOnDismissListener(x -> done.run()).show();
                        return;
                    }
                    // LibraryFolders.picked stored the new folder before this hook: the old one is put back until the last answer, so a game started meanwhile
                    // plays where it did (DefaultSaves.changed); the new one is stored only once the saves are in place
                    PeanutsPrefs.saveDir(a, before);
                    dev.peanuts.app.DefaultSaves.changed(a, before, path, ok -> { PeanutsPrefs.saveDir(a, ok ? path : before); done.run(); });
                }
                @Override public void removing(Activity a, String path, Runnable remove) {
                    // out of reach: nothing can be copied back, so it stops, as a game's start does. The folder itself gone or no All files access (unreachable): a
                    // folder gone for good can still be turned off, after a warning that the app's older copies play then. Only one game's folder in it gone:
                    // that game's card fixes it (Fix the saves folder); turning off without a copy would leave every other game on its older copy
                    String gone = dev.peanuts.app.DefaultSaves.outOfReach(a, path);
                    if (gone != null) {
                        boolean folder = dev.peanuts.app.DefaultSaves.unreachable(a, path) != null;
                        android.app.AlertDialog.Builder b = PUi.explain(a, folder ? "Pasta de saves fora de alcance" : "A pasta do save de um jogo sumiu",
                                gone + (folder ? "" : " O cartão dele na tela inicial tem \"Corrigir a pasta dos saves\", que põe o save de volta antes.") + " " + dev.peanuts.app.DefaultSaves.NOT_CHANGED, path)
                                .setPositiveButton("OK", null);
                        if (folder) b.setNeutralButton("Desligar assim mesmo", (d, w) -> PUi.confirmDanger(a, "Desligar sem copiar?",
                                        "Os saves em " + path + " não podem ser lidos agora, então nenhum é copiado de volta. Cada jogo usa a cópia que está no app, que pode ser "
                                        + "mais antiga, ou um save novo e vazio. Nada é apagado: quando a pasta voltar, defina de novo, e o app pergunta sobre cada jogo com dois saves diferentes.",
                                        "Desligar assim mesmo", () -> { dev.peanuts.app.DefaultSaves.forget(a, path); remove.run(); PeanutsPrefs.savesNoCartao(a, path); }));
                        b.show();
                        return;
                    }
                    PUi.confirmDanger(a, "Desligar a pasta de saves?", "O save de cada jogo é copiado de volta para o armazenamento do app e vale de lá. Um jogo com um save "
                            + "diferente em cada lugar pergunta qual manter. Os saves em " + path + " ficam como estão: nada é apagado.", "Desligar",
                            () -> dev.peanuts.app.DefaultSaves.changed(a, path, null, ok -> { if (ok) remove.run(); }));
                }
                @Override public CharSequence state(Context c, String path) {
                    int n = dev.peanuts.app.DefaultSaves.count(path);
                    return n == 0 ? "Nenhum save nela ainda" : n == 1 ? "Saves de 1 jogo" : "Saves de " + n + " jogos";
                }
                @Override public String removeLabel() { return "Desligar"; }
                @Override public CharSequence removeNote() { return "Desligar copia o save de cada jogo de volta para o app e pergunta sobre um jogo com dois saves diferentes. Os saves desta pasta ficam."; }
                @Override public CharSequence sheetLine(Context c, String path) { return SAVES.about; }
                @Override public CharSequence accessNeed(String path) { return "O app precisa do acesso a todos os arquivos para guardar os saves em " + path + ". Permita e escolha a pasta de novo."; }
            });

    /** A frontend's pictures (ES-DE, Cocoon: FrontendMedia): each game's cover and banner come from here, Game options › Pictures can still choose others */
    public static final FolderKind MEDIA = new FolderKind("media", "Imagens do launcher", "Imagens do launcher", "picture",
            "Capas e fundos do ES-DE, Cocoon e parecidos",
            "Cada jogo pega a capa e o fundo das imagens que o seu launcher guardou nesta pasta. O app copia e não muda nada aqui.",
            "Escolha a pasta downloaded_media do seu launcher", 75, 0, false,
            new FolderKind.Store() {
                @Override public List<String> read(android.content.Context c) { return PeanutsPrefs.mediaDirs(c); }
                @Override public void write(android.content.Context c, List<String> dirs) { PeanutsPrefs.mediaDirs(c, dirs); }
            },
            new FolderKind.Hooks() {
                @Override public CharSequence state(android.content.Context c, String path) {
                    String l = FrontendMedia.layout(FrontendMedia.systemDir(new java.io.File(path)));
                    if (l != null) return l;
                    return android.os.Environment.isExternalStorageManager() ? "Não há imagens de Switch do ES-DE ou Cocoon nela" : "Permita o acesso a todos os arquivos para ler";
                }
            });

    /**
     * The Frontend folder (issue #475, FrontendFolder): one folder where the app keeps a small entry file per game that is ready to play, which frontends
     * such as Cocoon list and start. Its store is FrontendFolder.set, so the entries move with Pick another and leave with Turn off (later, when that cannot
     * be done now); the row's line is what the last run did, and it follows each run.
     */
    public static final FolderKind FRONTEND = new FolderKind("frontend", "Pasta do launcher", "Launcher", "external",
            "Cada jogo pronto ganha aqui um arquivo pequeno que launchers como o Cocoon mostram e abrem.",
            "Cada jogo pronto tem aqui um arquivo pequeno com o nome dele. Launchers como o Cocoon mostram esses arquivos como jogos e abrem neste app. O app mantém os arquivos em dia e só mexe nos que escreveu.",
            "Escolha uma pasta de onde o seu launcher lista os jogos", 74, 1, false,
            new FolderKind.Store() {
                @Override public List<String> read(Context c) {
                    String d = PeanutsPrefs.frontendDir(c);
                    List<String> dirs = new ArrayList<>();
                    if (d != null) dirs.add(d);
                    return dirs;
                }
                @Override public void write(Context c, List<String> dirs) { FrontendFolder.set(c, dirs.isEmpty() ? null : dirs.get(0), null); }
            },
            new FolderKind.Hooks() {
                @Override public void removing(Activity a, String path, Runnable remove) {
                    PUi.confirmDanger(a, "Desligar a pasta do launcher?", "O app apaga os arquivos que escreveu em " + path + ", então os launchers deixam de mostrar esses jogos na próxima busca. Os jogos, montagens e saves ficam.",
                            "Desligar", remove);
                }
                @Override public CharSequence state(Context c, String path) { return FrontendFolder.state(c); }
                @Override public String removeLabel() { return "Desligar"; }
                @Override public CharSequence removeNote() { return "Desligar tira os arquivos que o app escreveu nesta pasta. Os jogos, montagens e saves ficam."; }
                @Override public CharSequence sheetLine(Context c, String path) { return FRONTEND.about; }   // not what the library found in it
                @Override public void rows(Activity a, Runnable refresh) { FrontendFolder.onRun(refresh); }
                @Override public void resumed(Activity a) { FrontendFolder.resumed(a); }
                @Override public CharSequence accessNeed(String path) { return "O app precisa do acesso a todos os arquivos para escrever os arquivos dos jogos em " + path + ". Permita e volte para cá."; }
            });

    public static final List<FolderKind> ALL = Collections.unmodifiableList(Arrays.asList(GAMES, ADDONS, BUILDS, SAVES, MEDIA, FRONTEND));

    /** The kind of this key, else null */
    public static FolderKind of(String key) {
        for (FolderKind k : ALL) if (k.key.equals(key)) return k;
        return null;
    }

    /** The kind whose picker this request code is, else null */
    public static FolderKind ofRequest(int request) {
        for (FolderKind k : ALL) if (k.request == request) return k;
        return null;
    }
}
