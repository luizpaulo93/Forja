// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peanuts.app;

import android.content.Context;

import java.io.File;

/** The game's Saves folder in Forja as its save folder, as if the player had picked it in the game's page (Folders). Never over a choice or a save that is there */
public final class ForjaSaves {
    private ForjaSaves() {}

    public static void liga(Context c, String titleId, File saves) {
        if (!saves.isDirectory()) return;
        String antes = Prefs.folder(c, "save_" + titleId);
        if (antes != null) {
            // the folder was renamed by the player: the same one, under its new name
            File a = new File(antes);
            if (!a.isDirectory() && !antes.equals(saves.getPath()) && antes.contains("[" + titleId.toUpperCase(java.util.Locale.ROOT) + "]")) Prefs.folder(c, "save_" + titleId, saves.getPath());
            return;
        }
        if (dev.peanuts.PeanutsPrefs.savesNoCartao(c) != null) return;   // jogando com os do aparelho até o cartão voltar: uma pasta própria agora deixaria de fora o save do cartão
        if (dev.peanuts.PeanutsPrefs.saveDir(c) != null || SavesFolder.holds(AppStorage.appSave(c, titleId))) return;
        Prefs.folder(c, "save_" + titleId, saves.getPath());
    }
}
