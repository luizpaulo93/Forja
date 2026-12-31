// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.movimento

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Process
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import app.forja.core.movimento.Jogadores
import app.forja.tela.Camera

/**
 * A câmera num jogo aberto, igual nos três consoles: a imagem, quem está nela, o cartão por cima do jogo e a linha que entrega o movimento ao motor muitas vezes por
 * segundo. O que muda de um console para outro fica em [Console].
 */
class CenaMovimento(private val a: Activity, private val e: Camera.Escolha, botoes: List<CartaoMovimento.Botao>, private val console: Console) {
    interface Console {
        /** Chamado na linha do movimento, a cada [CenaMovimento.PASSO] ms: lê os jogadores e entrega ao motor */
        fun manda(j: Jogadores, nanos: Long)
        /** Um botão do cartão, com o código que o console deu a ele */
        fun botao(jogador: Int, codigo: Int, aperta: Boolean)
        /** Os botões que o braço livre faz */
        fun gesto(jogador: Int, b: Boolean, aperta: Boolean)
    }

    val jogadores = Jogadores(e.direita, e.gestos)
    private var olho: Olho? = null
    private var envia: Thread? = null
    @Volatile private var descansa = false
    /** A outra mão segura o Nunchuk, posto com o jogo aberto: ela não aperta botões */
    @Volatile var outraMao = false
        set(v) { field = v; cartao.gestos = e.gestos && !v }
    private val cartao = CartaoMovimento(a, jogadores, e.gestos, botoes, console::botao, { olho?.troca(); jogadores.troca() }, ::volta)

    init { a.addContentView(cartao, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL)) }

    /** O menu do jogo abriu ou fechou, ou o jogo foi pausado */
    fun menu(aberto: Boolean) {
        descansa = aberto
        olho?.descansa = aberto
        cartao.visibility = if (aberto) View.INVISIBLE else View.VISIBLE
        if (aberto) jogadores.sumiu()
    }

    /** O jogo voltou para a frente, ou a pessoa pediu para tentar de novo */
    fun volta() {
        para()
        // com a câmera, sempre na horizontal, para qualquer dos dois lados: quem joga longe do tablet não pode ver a tela virar para a vertical
        a.runOnUiThread { a.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE }
        jogadores.recomeca()
        cartao.diz(CartaoMovimento.ABRINDO)
        olho = Olho(a, e.pessoas, { a.display?.rotation ?: 0 }, { c, achou, t, im ->
            if (!descansa) jogadores.leitura(c, achou, t)
            cartao.le(c, achou, im, olho)
        }, { s -> jogadores.sumiu(); cartao.falhou(s) }).also { it.descansa = descansa; it.abre() }
        envia = Thread({
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY) }   // o movimento chega ao jogo em passos iguais
            val antes = BooleanArray(e.pessoas * 2)
            try {
                while (!Thread.interrupted()) {
                    console.manda(jogadores, System.nanoTime())
                    if (e.gestos) for (i in antes.indices) {
                        val agora = !outraMao && if (i % 2 == 0) jogadores.a(i / 2) else jogadores.b(i / 2)
                        if (agora != antes[i]) { antes[i] = agora; console.gesto(i / 2, i % 2 == 1, agora) }
                    }
                    Thread.sleep(PASSO)
                }
            } catch (_: InterruptedException) {}
            for (i in antes.indices) if (antes[i]) console.gesto(i / 2, i % 2 == 1, false)
        }, "forja-movimento").apply { start() }
    }

    /** Fora do jogo a câmera fica desligada */
    fun para() {
        olho?.fecha(); olho = null
        envia?.interrupt(); envia = null
        jogadores.sumiu()
    }

    companion object { const val PASSO = 8L }
}
