// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja

import android.app.Application
import android.content.res.Configuration
import app.forja.wiiu.Iniciador
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.armsx2.Pasx2Application
import dev.peanuts.app.NxApp

/**
 * O app inteiro. Cada núcleo vive no seu processo: ":ps2" é o do ARMSX2; o processo principal, ":game", ":pack", ":selftest" e ":readiness" são os do
 * Peanuts. Cada um só inicia o que é dele, então uma falha de um lado não derruba o outro.
 */
class ForjaApp : Application(), ImageLoaderFactory {
    private val ps2: Pasx2Application by lazy { Pasx2Application(this) }
    private val processoPs2 get() = getProcessName().endsWith(":ps2")

    /** Antes de qualquer outra peça, em todos os processos: onde está a pasta Forja */
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(base)
        app.forja.tela.Cartao.abre(this, ':' !in getProcessName())
    }

    override fun onCreate() {
        super.onCreate()
        when (getProcessName().substringAfter(':', "")) {
            "ps2" -> ps2.onCreate()
            "snes", "n64" -> NxApp.leve(this)   // só as peças de tela
            "wiiu", "wiiulib" -> Iniciador.inicia(this)
            "dolphin" -> app.forja.dolphin.Iniciador.inicia(this)   // Wii e GameCube
            "medida" -> Unit                    // só mede onde a leitura da câmera é mais rápida
            "restart" -> Unit                   // só espera o jogo de Wii U fechar e o abre de novo
            else -> NxApp.iniciar(this)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (processoPs2) ps2.onConfigurationChanged()
    }

    override fun newImageLoader(): ImageLoader = ps2.newImageLoader()
}
