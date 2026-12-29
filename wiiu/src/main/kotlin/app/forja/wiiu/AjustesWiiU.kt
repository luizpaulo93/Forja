// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.wiiu

import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import dev.dfd.fractal.common.input.GamepadInputSource
import dev.dfd.fractal.common.ui.components.ActivityContent
import dev.dfd.fractal.common.ui.fractal.ButtonLegendHost
import dev.dfd.fractal.common.ui.fractal.GamepadUi
import dev.dfd.fractal.common.ui.localization.TranslatableContent
import dev.dfd.fractal.graphicpacks.GraphicPacksRoute
import dev.dfd.fractal.graphicpacks.graphicPacksNavigation
import dev.dfd.fractal.nativeinterface.NativeGraphicPacks
import dev.dfd.fractal.nativeinterface.NativeSettings
import dev.dfd.fractal.settings.SettingsRoute
import dev.dfd.fractal.settings.input.controller.AutoControllerMappingListener
import dev.dfd.fractal.settings.settingsNavigation
import dev.dfd.fractal.titlemanager.TitleManagerRoute
import dev.dfd.fractal.titlemanager.titleManagerNavigation

/** Todos os ajustes do motor, na tela dele. O que também existe nos ajustes do Forja volta para lá ao sair */
class AjustesWiiU : AppCompatActivity() {
    private val controles = AutoControllerMappingListener(this)
    private var pronto = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Iniciador.erro != null) {
            Toast.makeText(this, "O motor do Wii U não abriu neste aparelho: ${Iniciador.erro}", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        pronto = true
        setContent {
            TranslatableContent {
                ActivityContent {
                    ButtonLegendHost {
                        val nav = rememberNavController()
                        NavHost(
                            navController = nav, startDestination = SettingsRoute,
                            enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.None },
                            popEnterTransition = { EnterTransition.None }, popExitTransition = { ExitTransition.None },
                        ) {
                            settingsNavigation(nav, goToGraphicPacks = { nav.navigate(GraphicPacksRoute) }, goToTitleManager = { nav.navigate(TitleManagerRoute) })
                            graphicPacksNavigation(nav)
                            titleManagerNavigation(nav)
                        }
                    }
                }
            }
        }
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        GamepadUi.onMotion(event)
        GamepadInputSource.emitMotion(event)
        return GamepadInputSource.hasMotionSubscribers || super.dispatchGenericMotionEvent(event)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) GamepadUi.onTouch()
        return super.dispatchTouchEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        GamepadUi.onKey(event)
        GamepadInputSource.emitKey(event)
        return GamepadInputSource.hasKeySubscribers || super.dispatchKeyEvent(event)
    }

    override fun onStart() { super.onStart(); GamepadUi.start(this) }
    override fun onStop() { super.onStop(); GamepadUi.stop() }

    override fun onResume() {
        super.onResume()
        if (!pronto) return
        // o jogo, no processo dele, pode ter mudado o que está no disco
        runCatching { NativeSettings.reloadSettings(); NativeGraphicPacks.refreshGraphicPacks(); Preparo.leva(this, null, 0) }.onFailure { Log.w("Forja", "wiiu: ajustes", it) }
        controles.register()
    }

    override fun onPause() {
        super.onPause()
        if (!pronto) return
        controles.unregister()
        runCatching { Preparo.colhe(this, null, 0); NativeSettings.saveSettings() }.onFailure { Log.w("Forja", "wiiu: ajustes", it) }
    }
}
