package dev.peanuts.app;

import android.app.Application;

/** Runs first in every process of the app (the launcher, :game, :pack, :readiness, :selftest): a .nup picked in place opens there as any .nup (PickedNup) */
public final class NxApp {
    private NxApp() { }

    /** Forja: os processos dos outros núcleos, que só usam daqui as peças de tela */
    public static void leve(Application app) { PathUtil.app = app; }

    /** Forja: a classe Application é a do app inteiro (app.forja.ForjaApp), que chama isto nos processos do lado Switch */
    public static void iniciar(Application app) {
        PathUtil.app = app;   // a picked folder on an SD card or USB drive: its mount from StorageManager (PathUtil.listedMount)
        PickedNup.install(app);
        dev.peanuts.ui.AppScreens.install(app);   // the app's pages in other processes keep the second display's page (dev.peanuts.ui.AppScreens)
        dev.peanuts.build.Kits.attach(app);   // build kits: every process reads a fix release's game index (Kits.index), the packer's version check too
        dev.peanuts.build.PnkTrust.ensure(app);   // load bundled root_keys.toml and cached trust lists in every process (:pack included)
        dev.peanuts.build.PnkStore.setRemoveListener(dev.peanuts.app.TouchPage::dropKitControls);   // drop kit controller layouts when a kit is removed
        dev.peanuts.ui.SystemBars.install(app);   // landscape: the launcher's pages without Android's status and navigation bars, as a game
    }
}
