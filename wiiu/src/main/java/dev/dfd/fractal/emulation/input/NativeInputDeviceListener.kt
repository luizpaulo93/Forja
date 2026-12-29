package dev.dfd.fractal.emulation.input

import android.content.Context
import android.hardware.input.InputManager
import dev.dfd.fractal.common.input.InputDeviceListener
import dev.dfd.fractal.nativeinterface.NativeInput

class NativeInputDeviceListener(private val context: Context) {
    private val inputManager
        get() = context.getSystemService(Context.INPUT_SERVICE) as InputManager?

    private fun refreshControllers() {
        NativeInput.setControllers(app.forja.wiiu.Movimento.controles())   // Forja: a câmera também é um controle
    }

    private val listener = object : InputDeviceListener {
        override fun onInputDeviceChanged() = refreshControllers()
    }

    fun register() {
        inputManager?.registerInputDeviceListener(listener, null)
        refreshControllers()
    }

    fun unregister() {
        inputManager?.unregisterInputDeviceListener(listener)
    }
}