// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.dolphin

import android.util.Log
import app.forja.core.Pastas
import app.forja.core.Pastas.Console
import app.forja.tela.Dolphin
import org.dolphinemu.dolphinemu.NativeLibrary
import java.io.File

/**
 * O ponto exato em que a pessoa parou: a memória do console, guardada ao sair, ao ir para o fundo e de tempo em tempo, na pasta Saves do jogo. O motor abre
 * o jogo já nele. Se o save do próprio jogo for mais novo, vale o save.
 */
object Ponto {
    private const val TAG = "Forja"
    private lateinit var tela: JogoDolphin
    private val dir get() = File(tela.pasta, Pastas.SAVES + "/Estados")
    private val ponto get() = File(dir, "auto.dolphin")
    private val anterior get() = File(dir, "anterior.dolphin")
    /** De que motor e de que versão do jogo é o ponto */
    private val marca get() = File(dir, "auto.txt")
    /** Existe enquanto o jogo abre num ponto: se o app cair, na próxima vez ele abre pelo save */
    private val tentando get() = File(dir, "tentando")
    /** Diz que este ponto não serve para continuar, pela hora dele: o jogo parou logo depois, ou a pessoa saiu pelo menu do próprio jogo. O ponto fica guardado, e um mais novo volta a valer */
    private val deixado get() = File(dir, "deixado")
    private fun agora() = Dolphin.NUCLEO + "\n" + (tela.mods ?: "")

    @Volatile var retomou = false
        private set
    @Volatile var segundos = 0

    /** Na linha da emulação, antes de o jogo ligar */
    fun abre(t: JogoDolphin): String? {
        tela = t
        dir.mkdirs()
        if (anterior.isFile && !ponto.isFile) anterior.renameTo(ponto)   // o app caiu entre uma troca e outra
        File(dir, "novo.dolphin").delete()
        val f = ponto
        when {
            t.recomeca || Preparo.valor(Dolphin.RETOMA) != "1" || f.length() == 0L -> { tentando.delete(); return null }
            tentando.isFile -> {
                tentando.delete()
                t.avisa("Da última vez o ponto exato fechou o app, então o jogo abriu pelo save dele")
                return null
            }
            runCatching { marca.readText() }.getOrDefault(agora()) != agora() -> { t.avisa("O ponto guardado é de outra versão do motor ou do jogo, então ele abriu pelo save"); return null }
            runCatching { deixado.readText().trim() }.getOrNull() == f.lastModified().toString() -> { tentando.delete(); return null }
            saveMaisNovo(f) -> { t.avisa("O save do jogo é mais novo que o ponto em que você parou, então ele abriu por esse save"); return null }
        }
        runCatching { tentando.createNewFile() }
        retomou = true
        Log.i(TAG, "dolphin: abrindo no ponto, ${f.length() shr 20} MB")
        return f.path
    }

    /** O jogo está andando: o ponto entrou bem */
    fun entrou() { tentando.delete() }

    /** O jogo está parado, com a tela preta: guardar agora seria trocar o ponto bom por um que não anda */
    @Volatile var parado = false

    /** Da próxima vez o jogo abre pelo save dele. Nada é apagado */
    fun deixa() {
        if (!::tela.isInitialized) return
        entrou()
        if (ponto.isFile) runCatching { deixado.writeText(ponto.lastModified().toString()) }
    }

    private fun saveMaisNovo(f: File): Boolean {
        val s = if (SoDoJogo.console == Console.WII) Dolphin.saveWii(tela.chave)?.walkTopDown() else File(tela.pasta, Pastas.SAVES).walkTopDown().maxDepth(1)
        return (s?.filter { it.isFile && !it.name.startsWith(".") }?.maxOfOrNull { it.lastModified() } ?: 0L) > f.lastModified() + 60_000
    }

    /** Uma abertura do zero só troca o ponto que já existe depois de um minuto: uma olhada rápida não apaga onde a pessoa parou */
    private fun pode() = Motor.estado().let { it == Motor.RODANDO || it == Motor.PAUSADO } && (retomou || segundos >= 60 || !ponto.isFile) && segundos >= 3

    /** Guarda onde o jogo está, e só volta com tudo no disco. O motor escreve num arquivo novo, e a troca vem depois */
    @Synchronized
    fun guarda(): Boolean {
        if (!::tela.isInitialized || tentando.isFile || !pode()) return false
        if (parado) { Log.w(TAG, "dolphin: o jogo está parado, o ponto de antes ficou"); return false }
        val novo = File(dir, "novo.dolphin")
        novo.delete()
        val t0 = System.nanoTime()
        NativeLibrary.SaveStateAs(novo.path)
        for (i in 0 until 300) { if (novo.isFile) break; Thread.sleep(50) }
        if (novo.length() == 0L) { Log.w(TAG, "dolphin: o ponto não foi guardado"); return false }
        anterior.delete()
        if (ponto.isFile) ponto.renameTo(anterior)
        if (!novo.renameTo(ponto)) { anterior.renameTo(ponto); return false }
        runCatching { marca.writeText(agora()) }
        anterior.delete()
        retomou = true
        Log.i(TAG, "dolphin: ponto guardado, ${ponto.length() shr 20} MB em ${(System.nanoTime() - t0) / 1_000_000} ms")
        return true
    }
}
