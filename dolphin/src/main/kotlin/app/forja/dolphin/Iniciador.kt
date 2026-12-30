// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.dolphin

import android.app.Application
import android.content.Context
import android.util.Log
import org.dolphinemu.dolphinemu.DolphinApplication
import org.dolphinemu.dolphinemu.features.settings.model.NativeConfig
import org.dolphinemu.dolphinemu.utils.DirectoryInitialization

/** Liga o motor no processo ":dolphin", que é o do jogo e o das telas de ajuste dele */
object Iniciador {
    var erro: String? = null
        private set
    private var feito = false

    @Synchronized
    fun inicia(app: Application) {
        if (feito) return
        feito = true
        try {
            System.loadLibrary("dolphin")
            DolphinApplication.inicia(app)
            DirectoryInitialization.agora(app)
        } catch (e: UnsatisfiedLinkError) {
            erro = e.message ?: "o motor não carregou"
            Log.e("Forja", "dolphin: ", e)
            return
        }
        primeira(app)
    }

    /** O jeito do Forja, posto uma vez só: daí em diante vale o que a pessoa mudar em Todos os ajustes */
    private fun primeira(app: Application) {
        val p = app.getSharedPreferences("dolphin", Context.MODE_PRIVATE)
        if (p.getInt("base", 0) >= 1) return
        fun liga(arquivo: String, secao: String, chave: String, v: Boolean) = NativeConfig.setBoolean(NativeConfig.LAYER_BASE, arquivo, secao, chave, v)
        liga("Dolphin", "Analytics", "Enabled", false)
        liga("Dolphin", "Analytics", "PermissionAsked", true)
        liga("Dolphin", "Core", "EnableSaveStates", true)
        liga("Dolphin", "Interface", "OnScreenDisplayMessages", false)
        NativeConfig.save(NativeConfig.LAYER_BASE)
        p.edit().putInt("base", 1).apply()
    }
}
