// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.ps2

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import kr.co.iefriends.pcsx2.NativeApp
import java.io.File

/**
 * O código dos discos que só o núcleo sabe ler (CHD). Fica num processo à parte, ":ps2lib": carregar o núcleo no processo da biblioteca gastaria memória dela,
 * e um disco ruim que o derrubasse levaria a tela junto.
 */
class Leitor : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != "serial" || arg == null) return null
        val cru = runCatching {
            NativeApp.getGameSerialFromFd(ParcelFileDescriptor.open(File(arg), ParcelFileDescriptor.MODE_READ_ONLY).detachFd())
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return Bundle.EMPTY
        return Bundle().apply {
            putString("serial", cru.substringAfterLast(':').trim().uppercase())
            putBoolean("ps1", cru.startsWith("PS1", ignoreCase = true))
        }
    }

    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
