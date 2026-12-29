// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.wiiu

import android.app.Application
import android.util.Log
import dev.dfd.fractal.common.android.context.internalFolder
import dev.dfd.fractal.common.settings.AppSettingsStore
import dev.dfd.fractal.common.ui.localization.setLanguage
import dev.dfd.fractal.nativeinterface.NativeActiveSettings
import dev.dfd.fractal.nativeinterface.NativeEmulation
import dev.dfd.fractal.nativeinterface.NativeFiles
import dev.dfd.fractal.nativeinterface.NativeGraphicPacks
import dev.dfd.fractal.nativeinterface.NativeLogging
import dev.dfd.fractal.nativeinterface.NativeSwkbd
import kotlinx.coroutines.runBlocking

/** O que a CemuApplication do Fractal fazia ao abrir, para os processos do Wii U: ":wiiu" é o do jogo e ":wiiulib" o que lê os títulos e mostra os ajustes */
object Iniciador {
    var erro: String? = null
        private set
    private var feito = false

    @Synchronized
    fun inicia(app: Application) {
        if (feito) return
        feito = true
        AppSettingsStore.init(app)
        runCatching {
            runBlocking {
                AppSettingsStore.dataStore.updateData { it.copy(guiSettings = it.guiSettings.copy(language = "pt", onboardingCompleted = true, introOnLaunch = false)) }
            }
        }.onFailure { Log.w("Forja", "wiiu: ajustes", it) }
        try {
            System.loadLibrary("CemuAndroid")
        } catch (e: UnsatisfiedLinkError) {
            erro = e.message ?: "o motor não carregou"
            Log.e("Forja", "wiiu: ", e)
            return
        }
        val antes = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { NativeLogging.crashLog(Log.getStackTraceString(e)) }
            antes?.uncaughtException(t, e)
        }
        NativeFiles.initialize(app.contentResolver)
        setLanguage("pt", app)
        val dados = app.internalFolder()
        Dados.prepara(app, dados)
        Dados.daPessoa(dados)
        NativeEmulation.setDPI(app.resources.displayMetrics.density)
        NativeActiveSettings.initializeActiveSettings(userDataPath = dados.path, configPath = dados.path, dataPath = Dados.motor(app).path, cachePath = dados.path)
        NativeActiveSettings.setNativeLibDir(app.applicationInfo.nativeLibraryDir)
        NativeActiveSettings.setInternalDir(app.dataDir.absolutePath)
        NativeEmulation.initializeEmulation()
        NativeSwkbd.initializeSwkbd()
        NativeGraphicPacks.refreshGraphicPacks()
    }
}
