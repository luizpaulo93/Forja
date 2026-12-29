// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.wiiu

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process
import android.util.Log
import androidx.compose.ui.graphics.asAndroidBitmap
import dev.dfd.fractal.nativeinterface.NativeGameTitles
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Diz à biblioteca que jogo há num WUA, WUX, WUD ou WUHB: só o motor sabe abrir esses arquivos. Só o próprio app pergunta */
class LeitorWiiU : ContentProvider() {
    private val achados = ConcurrentHashMap<String, NativeGameTitles.TitleData>()
    private var ouvindo = false

    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (Binder.getCallingUid() != Process.myUid() || method != "titulo" || arg == null) return null
        if (Iniciador.erro != null) return null
        return try { titulo(File(arg)) } catch (e: Exception) { Log.w("Forja", "wiiu: $arg", e); null }
    }

    @Synchronized
    private fun titulo(f: File): Bundle? {
        if (!ouvindo) {
            ouvindo = true
            NativeGameTitles.setTitleListCallbacks(object : NativeGameTitles.TitleListCallbacks {
                override fun onTitleDiscovered(titleData: NativeGameTitles.TitleData) { achados["${titleData.path}|${titleData.titleId}"] = titleData }
                override fun onTitleRemoved(locationUID: Long) {}
            })
        }
        NativeGameTitles.addTitleFromPath(f.path)
        var t: NativeGameTitles.TitleData? = null
        for (vez in 0 until 20) {
            // um .wua pode trazer o jogo, a atualização e o DLC: o da lista é o jogo
            t = achados.values.filter { it.path.startsWith(f.path) }.sortedBy { if ((it.titleId ushr 32) == 0x00050000L) 0 else 1 }.firstOrNull()
            if (t != null) break
            Thread.sleep(100)
        }
        val x = t ?: return null
        val alto = x.titleId ushr 32
        if (alto == 0x0005000EL || alto == 0x0005000CL) return null
        val b = Bundle()
        b.putString("id", "%016X".format(x.titleId))
        b.putString("nome", x.name.replace(Regex("\\s+"), " ").trim())
        val r = x.region
        b.putString("regiao", if (r and 7 == 7) "" else if (r and 2 != 0) "EUA" else if (r and 4 != 0) "Europa" else if (r and 1 != 0) "Japão" else "")
        runCatching {
            NativeGameTitles.getGame(x.titleId)?.icon?.asAndroidBitmap()?.let { i ->
                val o = ByteArrayOutputStream()
                i.compress(Bitmap.CompressFormat.PNG, 100, o)
                b.putByteArray("icone", o.toByteArray())
            }
        }
        return b
    }

    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(u: Uri): String? = null
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
