// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.wiiu

import android.content.Context
import android.os.Environment
import android.util.Log
import app.forja.core.Pastas
import java.io.File
import java.util.zip.ZipInputStream

/** Onde ficam os arquivos do Wii U: Sistema/Dados do app/Wii U/Dados é o console (saves, sombreadores, pacotes), e dentro do app fica o que vem com o motor */
object Dados {
    val PASTAS = Pastas.daqui()

    fun pasta(c: Context): File {
        val d = File(PASTAS.console(Pastas.Console.WIIU), Pastas.DADOS)
        if (Environment.isExternalStorageManager() && app.forja.core.Lugar.pronto() && (d.isDirectory || d.mkdirs())) {
            runCatching { File(d, ".nomedia").createNewFile() }
            return d
        }
        return File(c.getExternalFilesDir(null) ?: c.filesDir, "wiiu").apply { mkdirs() }
    }

    /** Os perfis dos jogos e as fontes, lidos pelo motor */
    fun motor(c: Context) = File(c.filesDir, "wiiu-motor")

    /** Tira do APK o que o motor lê, uma vez por versão. Os pacotes gráficos vão para a pasta de dados, onde a pessoa também pode pôr os dela */
    fun prepara(c: Context, dados: File) {
        val marca = File(motor(c), "versao.txt")
        val agora = runCatching { c.assets.open("wiiu/versao.txt").use { it.readBytes().decodeToString().trim() } }.getOrNull() ?: return
        val pacotes = File(dados, "graphicPacks/downloadedGraphicPacks")
        val dela = runCatching { File(pacotes, "version.txt").readText() }.getOrNull()
        if (marca.isFile && marca.readText() == agora && dela != null) return
        try {
            val d = motor(c)
            d.deleteRecursively()
            // pacotes mais novos que a pessoa baixou pela tela de pacotes ficam como estão
            val poePacotes = dela == null || dela.startsWith("forja-")
            if (poePacotes) pacotes.deleteRecursively()
            ZipInputStream(c.assets.open("wiiu/dados.zip").buffered(1 shl 16)).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (e.isDirectory || e.name.split('/').any { it == ".." }) continue
                    val alvo = when {
                        e.name.startsWith("dados/") -> File(d, e.name.substring(6))
                        e.name.startsWith("graphicPacks/") && poePacotes -> File(pacotes, e.name.substring(13))
                        else -> null
                    } ?: continue
                    alvo.parentFile?.mkdirs()
                    alvo.outputStream().use { z.copyTo(it, 1 shl 16) }
                }
            }
            marca.writeText(agora)
        } catch (e: java.io.IOException) {
            Log.w("Forja", "wiiu: arquivos do motor", e)
        }
    }

    /** O que é do console da pessoa e está em Forja/Sistema */
    fun daPessoa(dados: File): Boolean {
        var mudou = false
        val s = PASTAS.sistema()
        for (n in arrayOf("keys.txt", "otp.bin", "seeprom.bin")) {
            val f = acha(s, n, 0) ?: continue
            val a = File(dados, n)
            if (a.isFile && a.length() == f.length() && a.lastModified() >= f.lastModified()) continue
            runCatching { f.copyTo(a, overwrite = true); mudou = true }.onFailure { Log.w("Forja", "wiiu: $n", it) }
        }
        return mudou
    }

    fun acha(d: File, nome: String, fundo: Int): File? {
        val l = d.listFiles() ?: return null
        l.firstOrNull { it.isFile && it.name.equals(nome, true) }?.let { return it }
        if (fundo < 2) for (x in l) if (x.isDirectory && x.name != Pastas.APP) acha(x, nome, fundo + 1)?.let { return it }
        return null
    }
}
