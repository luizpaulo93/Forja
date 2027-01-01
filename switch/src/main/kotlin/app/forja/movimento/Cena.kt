// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.movimento

import android.app.Activity
import app.forja.core.celular.Celulares
import app.forja.core.movimento.Fonte
import app.forja.tela.Camera

/** De onde vem o movimento num jogo aberto: da câmera ([CenaMovimento]), de um celular na mão ([CenaCelular]) ou dos dois ([CenaDupla]). O console não precisa saber qual */
interface Cena {
    /** O menu do jogo abriu ou fechou, ou o jogo foi pausado */
    fun menu(aberto: Boolean)
    /** O jogo voltou para a frente */
    fun volta()
    /** Fora do jogo nada fica ligado */
    fun para()
    /** O Nunchuk entrou ou saiu */
    fun refaz() {}

    /** O que muda de um console para outro */
    interface Console {
        /** Chamado na linha do movimento, muitas vezes por segundo: lê os jogadores e entrega ao motor */
        fun manda(j: Fonte, nanos: Long)
        /** Um botão do cartão da câmera, com o código que o console deu a ele */
        fun botao(jogador: Int, codigo: Int, aperta: Boolean)
        /** Os botões que o braço livre faz */
        fun gesto(jogador: Int, b: Boolean, aperta: Boolean)
        /** Os botões do celular antes e agora, nos bits de app.forja.core.celular.Recado, e o direcional de toque, de -1 a 1, para a direita e para cima */
        fun celular(jogador: Int, antes: Int, agora: Int, x: Float, y: Float)
        /** Quais jogadores têm um celular ligado agora */
        fun ligados(l: BooleanArray)
        /** O desenho dos botões no celular: Recado.WII e os outros */
        fun desenho(): Int
    }

    companion object {
        @JvmStatic fun nova(a: Activity, e: Camera.Escolha, jogo: String, botoes: List<CartaoMovimento.Botao>, c: Console): Cena = when {
            e.juntos() -> CenaDupla(CenaMovimento(a, e, botoes, c), CenaCelular(a, e, jogo, c))
            e.celular -> CenaCelular(a, e, jogo, c)
            else -> CenaMovimento(a, e, botoes, c)
        }
    }
}

/** A câmera e os celulares no mesmo jogo: o corpo faz o movimento, e o celular, o ponteiro e os botões. Quem junta os dois é o console, na linha do celular */
class CenaDupla(val camera: CenaMovimento, private val celular: CenaCelular) : Cena {
    override fun menu(aberto: Boolean) { camera.menu(aberto); celular.menu(aberto) }
    override fun volta() { camera.volta(); celular.volta() }
    override fun para() { camera.para(); celular.para() }
    override fun refaz() { celular.refaz() }
}
