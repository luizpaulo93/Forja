// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.vita;

import android.app.Application;
import android.util.Log;

import org.libsdl.vita.SDLActivity;
import org.vita3k.emulator.AndroidDiagnostics;

/** Liga o motor no processo ":vita", como fazia a Vita3KApplication */
public final class Iniciador {
    private Iniciador() {}
    /** Por que o motor não carregou; null quando está pronto */
    static String erro = "o motor não foi ligado";

    public static synchronized void inicia(Application app) {
        if (erro == null) return;
        AndroidDiagnostics.app = app;
        try {
            System.loadLibrary("Vita3K");
            SDLActivity.nativeSetenv("SDL_ANDROID_ALLOW_RECREATE_ACTIVITY", "1");
            erro = null;
        } catch (UnsatisfiedLinkError e) {
            erro = e.getMessage() == null ? "o motor não carregou" : e.getMessage();
            Log.e("Forja", "vita: ", e);
        }
    }
}
