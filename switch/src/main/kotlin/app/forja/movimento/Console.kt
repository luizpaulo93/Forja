// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.movimento

import app.forja.core.celular.Celulares

/** O que os celulares de um jogo aberto ([CenaCelular]) pedem ao console: o que muda de um para outro */
interface Console {
    /** Chamado na linha do movimento, muitas vezes por segundo: lê os jogadores e entrega ao motor */
    fun manda(j: Celulares, nanos: Long)
    /** Os botões do celular antes e agora, nos bits de app.forja.core.celular.Recado, e os dois direcionais de toque, de -1 a 1, para a direita e para cima. O segundo só existe nos desenhos deitados */
    fun celular(jogador: Int, antes: Int, agora: Int, x: Float, y: Float, x2: Float, y2: Float)
    /** Quais jogadores têm um celular ligado agora */
    fun ligados(l: BooleanArray)
    /** O desenho dos botões no celular: Recado.WII e os outros */
    fun desenho(): Int
    /** O movimento vai ao motor assim que chega da rede, e não só no passo certo de cada vez */
    val naHora: Boolean get() = false
    /** Mais um celular leu o código do controle por IP: guarda a conta nova e monta os controles de novo. Na linha da tela */
    fun maisUm() {}
}
