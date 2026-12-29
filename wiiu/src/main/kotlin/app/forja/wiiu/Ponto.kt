// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.wiiu

import android.util.Log
import app.forja.tela.WiiU
import dev.dfd.fractal.nativeinterface.NativeActiveSettings
import dev.dfd.fractal.nativeinterface.NativeEmulation
import dev.dfd.fractal.nativeinterface.NativeSaveState
import java.io.File

/**
 * O ponto exato em que a pessoa parou: a memória inteira do Wii U, guardada ao sair, ao ir para o fundo e de tempo em tempo, e devolvida ao abrir. O jogo
 * primeiro liga como sempre, e o ponto entra quando ele começa a desenhar. Se não entrar, o jogo segue pelo save dele, e a pessoa fica sabendo.
 */
object Ponto {
    private const val TAG = "Forja"

    @Volatile var tela: JogoWiiU? = null
    @Volatile var noMenu = false
    @Volatile var rodando = false
        private set
    @Volatile private var voltando = false
    @Volatile private var retomou = false
    @Volatile var desistiu = false
    @Volatile var segundos = 0

    private fun id() = runCatching { NativeEmulation.getForegroundTitleId() }.getOrDefault(0L)
    private fun pasta(id: Long) = File(NativeActiveSettings.getUserDataPath(), "saveStates/%016x".format(id))
    private fun arquivo(id: Long) = File(pasta(id), "slot_${NativeSaveState.AUTO_SLOT}.fsst")
    private fun anterior(id: Long) = File(pasta(id), "forja-anterior.fsst")
    /** Existe enquanto um ponto está entrando: se o app cair, na próxima vez o jogo abre pelo save dele */
    private fun tentativa(id: Long) = File(pasta(id), "forja-tentando")

    /** Chamado pela tela quando o jogo já está ligado */
    fun comecou() {
        val a = tela ?: return
        rodando = true
        segundos = 0
        Movimento.comecou(a)
        val i = id()
        val f = arquivo(i)
        val tenta = tentativa(i)
        anterior(i).let { if (it.length() > 0L && (!f.exists() || f.delete())) it.renameTo(f) }   // o motor caiu enquanto guardava: vale o ponto de antes
        when {
            a.recomeca || WiiU.valor(a, a.chave, WiiU.RETOMA) != "1" || f.length() == 0L -> { tenta.delete(); return }
            tenta.isFile -> {
                tenta.delete()
                a.avisa("Da última vez o ponto exato fechou o app, então o jogo abriu pelo save dele")
                return
            }
            saveMaisNovo(a, f) -> { a.avisa("O save do jogo é mais novo que o ponto em que você parou, então ele abriu por esse save"); return }
        }
        voltando = true
        desistiu = false
        a.cortina("Voltando para onde você parou…", "Abrir pelo save do jogo") { desistiu = true }
        Thread({ volta(a, i, f, tenta) }, "forja-ponto").start()
    }

    private fun saveMaisNovo(a: JogoWiiU, f: File): Boolean {
        val c = a.chave
        if (c.length != 16) return false
        val d = File(NativeActiveSettings.getMLCPath(), "usr/save/${c.substring(0, 8).lowercase()}/${c.substring(8).lowercase()}/user")
        val t = d.walkTopDown().filter { it.isFile }.maxOfOrNull { it.lastModified() } ?: return false
        return t > f.lastModified() + 60_000
    }

    private fun volta(a: JogoWiiU, i: Long, f: File, tenta: File) {
        var motivo: String? = null
        var entrou = false
        var desenhou = 0
        for (vez in 0 until 240) {
            if (desistiu || a.saindo) break
            Thread.sleep(500)
            if (NativeEmulation.getFps() > 0.5) desenhou++
            if (desenhou < 3) continue
            runCatching { tenta.createNewFile() }
            val r = NativeSaveState.loadState(NativeSaveState.AUTO_SLOT)
            Log.i(TAG, "wiiu: ponto, tentativa $vez, resultado $r, ${NativeSaveState.getLastOperationMs()} ms")
            if (r == NativeSaveState.RESULT_OK) { entrou = true; break }
            tenta.delete()
            when (r) {
                NativeSaveState.RESULT_NOT_READY, NativeSaveState.RESULT_BUSY, NativeSaveState.RESULT_FREEZE_TIMEOUT, NativeSaveState.RESULT_NOT_RUNNING -> Thread.sleep(500)
                NativeSaveState.RESULT_OTHER_BUILD -> { motivo = "ele é de outra versão do Forja"; break }
                NativeSaveState.RESULT_RPX_MISMATCH, NativeSaveState.RESULT_TITLE_MISMATCH -> { motivo = "a versão do jogo mudou"; break }
                else -> { motivo = "o arquivo do ponto está com defeito"; break }
            }
        }
        if (entrou) {
            // o jogo tem que continuar desenhando
            var vivo = 0
            for (s in 0 until 24) {
                Thread.sleep(500)
                if (NativeEmulation.getFps() > 0.5 && s >= 3) vivo++
                if (vivo >= 4 || a.saindo || !a.naFrente) break
            }
            tenta.delete()
            if (vivo < 4 && !a.saindo && a.naFrente) {
                Log.w(TAG, "wiiu: o jogo parou depois do ponto")
                a.runOnUiThread { a.tiraCortina(); a.reabrePeloSave() }
                return
            }
            retomou = true
        } else if (!a.saindo) {
            a.runOnUiThread {
                a.avisa(when {
                    desistiu -> "O jogo abriu pelo save dele. O ponto em que você parou continua guardado por um minuto de jogo"
                    motivo != null -> "Não deu para voltar ao ponto exato: $motivo. O jogo abriu pelo save dele"
                    else -> "O jogo demorou demais para ligar, e o ponto exato não entrou. Ele abriu pelo save dele"
                })
            }
        }
        voltando = false
        segundos = 0
        a.runOnUiThread { a.tiraCortina() }
    }

    /** Uma abertura do zero só troca o ponto que já existe depois de um minuto: uma olhada rápida não apaga onde a pessoa parou */
    private fun pode(i: Long) = rodando && !voltando && (retomou || segundos >= 60 || !arquivo(i).isFile)

    @Volatile var guardando: Thread? = null
    fun termina() { runCatching { guardando?.join(8000) } }

    /** Guarda onde o jogo está. Demora um ou dois segundos, e só volta com tudo no disco */
    @Synchronized
    fun guarda(): Boolean {
        val i = id()
        if (!pode(i) || NativeEmulation.getFps() <= 0.0 && segundos < 5) return false
        val f = arquivo(i)
        val antes = anterior(i)
        f.parentFile?.mkdirs()
        if (f.isFile) { antes.delete(); f.renameTo(antes) }
        Log.i(TAG, "wiiu: guardando o ponto, ${NativeEmulation.getFps()} quadros/s")
        val r = NativeSaveState.saveState(NativeSaveState.AUTO_SLOT, null)
        Log.i(TAG, "wiiu: ponto guardado, resultado $r, ${f.length() shr 20} MB, ${NativeSaveState.getLastOperationMs()} ms")
        if (r != NativeSaveState.RESULT_OK || f.length() == 0L) { f.delete(); antes.renameTo(f); return false }
        antes.delete()
        retomou = true   // daqui em diante o ponto guardado é o desta abertura, e os próximos sempre o trocam
        File(f.parentFile, "undo.fsst").delete()   // a cópia que o motor faz antes de trocar a memória: do tamanho do ponto, e já não serve
        return true
    }
}
