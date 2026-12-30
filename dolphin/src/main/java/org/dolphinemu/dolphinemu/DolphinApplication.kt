// SPDX-License-Identifier: GPL-2.0-or-later

package org.dolphinemu.dolphinemu

import android.app.Activity
import android.app.Application
import android.content.Context
import android.hardware.usb.UsbManager
import org.dolphinemu.dolphinemu.utils.ActivityTracker
import org.dolphinemu.dolphinemu.utils.GCAdapter
import org.dolphinemu.dolphinemu.utils.WiimoteAdapter

/** Forja: o app é um só (app.forja.ForjaApp). Isto guarda o que o Dolphin espera dele, no processo de Wii e GameCube */
object DolphinApplication {
    private lateinit var app: Application
    private val activityTracker = ActivityTracker()

    /** A biblioteca nativa já tem que estar carregada */
    fun inicia(a: Application) {
        app = a
        a.registerActivityLifecycleCallbacks(activityTracker)
        val usbManager = a.getSystemService(Context.USB_SERVICE) as UsbManager
        GCAdapter.manager = usbManager
        WiimoteAdapter.manager = usbManager
    }

    @JvmStatic
    fun getAppContext(): Context = app

    @JvmStatic
    fun getAppActivity(): Activity? = activityTracker.currentActivity
}
