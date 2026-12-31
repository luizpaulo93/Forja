// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.wiiu

import android.content.Context
import android.util.Log
import app.forja.core.Contrato
import app.forja.core.Pastas.Console
import app.forja.core.movimento.Jogadores
import app.forja.movimento.CartaoMovimento.Botao
import app.forja.movimento.CenaMovimento
import app.forja.tela.Camera
import dev.dfd.fractal.common.android.inputdevice.listGameControllers
import dev.dfd.fractal.common.android.inputdevice.toControllerInfo
import dev.dfd.fractal.nativeinterface.NativeInput
import dev.dfd.fractal.nativeinterface.NativeInput.WiimoteButton
import dev.dfd.fractal.settings.input.controller.AutoControllerMapping
import dev.dfd.fractal.settings.input.controller.InputMapper

/**
 * Jogar com o corpo: enquanto o jogo está aberto, o segundo controle do console, e o terceiro se forem duas pessoas, vira um Wii Remote na mão de quem está na
 * frente da câmera. O primeiro continua sendo o GamePad, com a tela de toque. Um controle de verdade aperta os botões de quem está na câmera, ou é o jogador
 * seguinte, como a pessoa escolheu. Vale só para esta abertura: os controles da pessoa não mudam.
 */
object Movimento : CenaMovimento.Console {
    private const val VAGA = 1   // a do primeiro jogador; a do segundo vem depois
    private const val CAMERA = "forja-camera"
    private const val GAMEPAD = "forja-gamepad"
    private const val PRO = "forja-pro"

    @Volatile var ativo = false
        private set
    private var tela: JogoWiiU? = null
    private var e: Camera.Escolha? = null
    private var cena: CenaMovimento? = null
    private val g = FloatArray(3)

    private fun nome(j: Int) = if (j == 0) CAMERA else "$CAMERA-${j + 1}"

    /** Os controles ligados ao aparelho, com a câmera junto quando ela está em uso */
    @JvmStatic
    fun controles(): Array<NativeInput.ControllerInfo> {
        val l = listGameControllers().map { it.toControllerInfo() }
        return (if (ativo) l + (0 until e!!.pessoas).map { NativeInput.ControllerInfo(-77 - it, nome(it), "Câmera ${it + 1}", hasRumble = false, hasMotion = true) } else l).toTypedArray()
    }

    /** Os botões dos controles de verdade vão para o Wii Remote da câmera, ou cada um para uma vaga depois das dela. Nada disto fica guardado */
    @JvmStatic
    fun mapeia(c: Context) {
        val x = e
        if (!ativo || x == null) return
        val l = AutoControllerMapping.listAutoMappableControllers()
        val donos = (VAGA until NativeInput.MAX_CONTROLLERS).associateWithTo(HashMap<Int, Set<String>>()) { NativeInput.getMappedControllerDescriptors(it).toSet() }
        for (d in l) {
            if (donos.values.any { d.descriptor in it }) continue   // já tem a sua vaga, e não muda dela quando outro controle sai
            // o primeiro controle é do primeiro na câmera, o segundo do segundo; quem sobra é outro jogador
            val vaga = ((if (x.ajuda) VAGA else VAGA + x.pessoas) until NativeInput.MAX_CONTROLLERS).firstOrNull { v -> l.none { it.descriptor in donos.getValue(v) } } ?: return
            donos[vaga] = donos.getValue(vaga) + d.descriptor
            if (vaga >= VAGA + x.pessoas && !(NativeInput.saveControllerTypeProfile(PRO, NativeInput.EmulatedControllerType.PRO) && NativeInput.useControllerProfileInRunningGame(vaga, PRO))) continue
            InputMapper.mapAllInputs(d.id, vaga, AutoControllerMapping.defaultLayout(c))
        }
    }

    /** O jogo ligou */
    fun comecou(a: JogoWiiU) {
        if (ativo) return
        val x = Camera.escolha(a, Console.WIIU, a.chave, a.intent.getStringExtra(Contrato.NOME)) ?: return
        if (!Camera.pode(a)) { a.avisa("O Forja está sem a permissão da câmera. Ligue de novo Jogar com a câmera, na página do jogo"); return }
        val feito = runCatching {
            // o primeiro é o GamePad, também se um ajuste antigo deste jogo o trocou: um Pro ali tomaria do Wii Remote o lugar de primeiro controle sem fio
            if (NativeInput.getControllerType(0) != NativeInput.EmulatedControllerType.VPAD && NativeInput.saveControllerTypeProfile(GAMEPAD, NativeInput.EmulatedControllerType.VPAD)) NativeInput.useControllerProfileInRunningGame(0, GAMEPAD)
            (0 until x.pessoas).all { NativeInput.saveControllerTypeProfile(nome(it), NativeInput.EmulatedControllerType.WIIMOTE) && NativeInput.useControllerProfileInRunningGame(VAGA + it, nome(it)) }
        }.getOrElse { Log.w("Forja", "movimento", it); false }
        if (!feito) { a.avisa("A câmera não entrou como controle neste jogo"); return }
        e = x
        ativo = true
        tela = a
        for (j in 0 until x.pessoas) NativeInput.setControllerSettings(VAGA + j, nome(j), "Câmera ${j + 1}", NativeInput.ControllerSettings(motion = true))
        mapeia(a)
        NativeInput.setControllers(controles())
        Log.i("Forja", "movimento: Wii U, ${x.pessoas} na câmera, tipos ${(0..x.pessoas + 1).map { NativeInput.getControllerType(it) }}, mãos ${x.direita.map { if (it) "direita" else "esquerda" }}, controle ${if (x.ajuda) "ajuda" else "outro jogador"}")
        cena = CenaMovimento(a, x, BOTOES, this)
        if (Ponto.noMenu) menu(true)
        if (a.naFrente) volta()
    }

    fun menu(aberto: Boolean) { cena?.menu(aberto) }
    fun volta() { cena?.volta() }
    fun para() { cena?.para() }

    override fun manda(j: Jogadores, nanos: Long) {
        for (i in 0 until j.quantos()) {
            j.le(i, nanos, g)
            // o motor troca o sinal do primeiro eixo; o giro ele ainda não entrega aos jogos
            NativeInput.onControllerMotion(nome(i), nanos, 0f, 0f, 0f, -g[0], g[1], g[2])
        }
    }
    override fun botao(jogador: Int, codigo: Int, aperta: Boolean) { NativeInput.onOverlayButton(VAGA + jogador, codigo, aperta) }
    override fun gesto(jogador: Int, b: Boolean, aperta: Boolean) = botao(jogador, if (b) WiimoteButton.B else WiimoteButton.A, aperta)

    private val BOTOES = listOf(Botao("◀", "Esquerda", WiimoteButton.LEFT), Botao("▲", "Cima", WiimoteButton.UP), Botao("▼", "Baixo", WiimoteButton.DOWN), Botao("▶", "Direita", WiimoteButton.RIGHT),
        Botao("A", "A", WiimoteButton.A), Botao("B", "B", WiimoteButton.B), Botao("−", "Menos", WiimoteButton.MINUS), Botao("+", "Mais", WiimoteButton.PLUS))
}
