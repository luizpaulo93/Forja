package dev.dfd.fractal.common.android.context

import android.content.Context
import android.os.Build
import android.os.Vibrator
import android.os.VibratorManager
import java.io.File

private var s_internalFolder: File? = null

/** Forja: a pasta de dados do Wii U é uma das pastas do Forja, à vista da pessoa */
fun Context.internalFolder(): File = s_internalFolder ?: app.forja.wiiu.Dados.pasta(this).also { s_internalFolder = it }

fun Context.getDeviceVibrator(): Vibrator {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        return vibratorManager.defaultVibrator
    } else {
        @Suppress("deprecation")
        return getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }
}