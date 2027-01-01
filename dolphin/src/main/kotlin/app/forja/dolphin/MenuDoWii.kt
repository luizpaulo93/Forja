// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.dolphin

import android.util.Log
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * "Voltar ao menu do Wii", de dentro do jogo. O jogo pergunta ao console se o menu está instalado e, sem ele, apaga a tela e fica parado para sempre. Aqui fica
 * no lugar dele um título do próprio Forja, vazio, que não traz nada da Nintendo: o jogo o abre, o motor avisa que o título mudou, e a biblioteca volta.
 */
object MenuDoWii {
    /** O nome que o motor dá ao título quando ele abre */
    const val TITULO = "0000000100000002"
    private const val ID = 0x0000000100000002L
    private const val IOS = 0x0000000100000050L

    /** Um programa de uma instrução, que espera parado. A segunda só marca o arquivo como de Wii */
    private fun programa() = ByteBuffer.allocate(0x120).apply {
        putInt(0x00, 0x100); putInt(0x48, 0x80003400.toInt()); putInt(0x90, 0x20); putInt(0xE0, 0x80003400.toInt())
        putInt(0x100, 0x48000000); putInt(0x104, 0x7C13FBA6)
    }.array()

    private fun tmd(p: ByteArray) = ByteBuffer.allocate(0x1E4 + 36).apply {
        putInt(0, 0x10001); putLong(0x184, IOS); putLong(0x18C, ID); putInt(0x194, 1); putShort(0x1DE, 1)
        putShort(0x1E4 + 6, 1); putLong(0x1E4 + 8, p.size.toLong())
        position(0x1E4 + 16); put(MessageDigest.getInstance("SHA-1").digest(p))
    }.array()

    private fun bilhete() = ByteBuffer.allocate(0x2A4).apply { putInt(0, 0x10001); putLong(0x1DC, ID) }.array()

    /** [nand]: a memória do console. Um menu que a pessoa mesma instalou fica como está */
    fun poe(nand: File) {
        val c = File(nand, "title/00000001/00000002/content"); val t = File(nand, "ticket/00000001/00000002.tik")
        val p = programa(); val m = tmd(p); val b = bilhete(); val f = File(c, "title.tmd")
        runCatching {
            if (f.length() > 0 && !f.readBytes().contentEquals(m)) return
            if (t.length() > 0 && !t.readBytes().contentEquals(b)) return
            c.mkdirs(); t.parentFile?.mkdirs()
            for ((x, v) in listOf(File(c, "00000000.app") to p, t to b, f to m)) if (x.length() != v.size.toLong()) x.writeBytes(v)
        }.onFailure { Log.w("Forja", "dolphin: o lugar do menu do Wii", it) }
    }
}
