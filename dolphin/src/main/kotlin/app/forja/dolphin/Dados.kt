// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.dolphin

import android.content.Context
import android.os.Environment
import android.util.Log
import app.forja.core.Pastas
import java.io.File
import java.util.zip.ZipInputStream

/** Onde ficam os arquivos do Wii e do GameCube: Sistema/Dados do app/Wii/Dados é a memória dos dois consoles, e dentro do app fica o que vem com o motor */
object Dados {
    private val PASTAS = Pastas.daqui()

    fun pasta(c: Context): File {
        val d = File(PASTAS.console(Pastas.Console.WII), Pastas.DADOS)
        if (Environment.isExternalStorageManager() && app.forja.core.Lugar.pronto() && (d.isDirectory || d.mkdirs())) {
            runCatching { File(d, ".nomedia").createNewFile() }
            return d
        }
        return File(c.getExternalFilesDir(null) ?: c.filesDir, "dolphin").apply { mkdirs() }
    }

    /** Os arquivos que o motor lê (correções de cada jogo, fontes, nomes), tirados do APK uma vez por versão */
    fun motor(c: Context): File {
        val d = File(c.filesDir, "dolphin-motor")
        val marca = File(d, "forja-versao.txt")
        val agora = runCatching { c.assets.open("dolphin/versao.txt").use { it.readBytes().decodeToString().trim() } }.getOrDefault("")
        if (marca.isFile && marca.readText() == agora) return d
        try {
            d.deleteRecursively()
            d.mkdirs()
            ZipInputStream(c.assets.open("dolphin/dados.zip").buffered(1 shl 16)).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    val nome = e.name.removePrefix("Sys/")
                    if (e.isDirectory || nome.isEmpty() || nome.split('/').any { it == ".." }) continue
                    val alvo = File(d, nome)
                    alvo.parentFile?.mkdirs()
                    alvo.outputStream().use { z.copyTo(it, 1 shl 16) }
                }
            }
            marca.writeText(agora)
        } catch (e: java.io.IOException) {
            Log.w("Forja", "dolphin: arquivos do motor", e)
        }
        return d
    }
}
