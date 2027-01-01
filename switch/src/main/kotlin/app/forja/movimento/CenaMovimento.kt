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
 * segundo. O que muda de um console para outro fica em [Cena.Console].
 */
class CenaMovimento(private val a: Activity, private val e: Camera.Escolha, botoes: List<CartaoMovimento.Botao>, private val console: Cena.Console) : Cena {
    val jogadores = Jogadores(e.direita.copyOf(e.naCamera), e.gestos, e.resposta)
    private var olho: Olho? = null
    private var envia: Thread? = null
    @Volatile private var descansa = false
    /** O braço livre não aperta botões: a mão dele segura o Nunchuk, posto com o jogo aberto, ou os botões estão no celular */
    @Volatile var semBraco = false
        set(v) { field = v; cartao.gestos = e.gestos && !v }
    private val cartao = CartaoMovimento(a, jogadores, e.gestos, botoes, console::botao, { olho?.troca(); jogadores.troca() }, ::volta)

    init { a.addContentView(cartao, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL)) }

    /** O menu do jogo abriu ou fechou, ou o jogo foi pausado */
    override fun menu(aberto: Boolean) {
        descansa = aberto
        olho?.descansa = aberto
        cartao.visibility = if (aberto) View.INVISIBLE else View.VISIBLE
        if (aberto) jogadores.sumiu()
    }

    /** O jogo voltou para a frente, ou a pessoa pediu para tentar de novo */
    override fun volta() {
        para()
        // com a câmera, sempre na horizontal, para qualquer dos dois lados: quem joga longe do tablet não pode ver a tela virar para a vertical
        a.runOnUiThread { a.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE }
        jogadores.recomeca()
        cartao.diz(CartaoMovimento.ABRINDO)
        olho = Olho(a, e.naCamera, { a.display?.rotation ?: 0 }, { c, achou, t, im ->
            if (!descansa) jogadores.leitura(c, achou, t)
            cartao.le(c, achou, im, olho)
        }, { s -> jogadores.sumiu(); cartao.falhou(s) }).also { it.descansa = descansa; it.abre() }
        envia = Thread({
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY) }   // o movimento chega ao jogo em passos iguais
            val antes = BooleanArray(e.naCamera * 2)
            try {
                while (!Thread.interrupted()) {
                    console.manda(jogadores, System.nanoTime())
                    if (e.gestos) for (i in antes.indices) {
                        val agora = !semBraco && if (i % 2 == 0) jogadores.a(i / 2) else jogadores.b(i / 2)
                        if (agora != antes[i]) { antes[i] = agora; console.gesto(i / 2, i % 2 == 1, agora); cartao.aceso(i / 2, antes[i / 2 * 2], antes[i / 2 * 2 + 1]) }
                    }
                    Thread.sleep(PASSO)
                }
            } catch (_: InterruptedException) {}
            for (i in antes.indices) if (antes[i]) console.gesto(i / 2, i % 2 == 1, false)
        }, "forja-movimento").apply { start() }
    }

    /** Fora do jogo a câmera fica desligada */
    override fun para() {
        olho?.fecha(); olho = null
        envia?.interrupt(); envia = null
        jogadores.sumiu()
    }

    companion object { const val PASSO = 8L }
}
