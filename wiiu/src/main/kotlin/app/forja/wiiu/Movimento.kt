// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.wiiu

import android.content.Context
import android.util.Log
import android.view.InputDevice
import app.forja.core.Contrato
import app.forja.core.Pastas.Console
import app.forja.core.controle.Controles
import app.forja.core.celular.Celulares
import app.forja.core.celular.Recado
import app.forja.movimento.CenaCelular
import app.forja.tela.ComCelular
import dev.dfd.fractal.common.android.inputdevice.listGameControllers
import dev.dfd.fractal.common.android.inputdevice.toControllerInfo
import dev.dfd.fractal.nativeinterface.NativeInput
import dev.dfd.fractal.nativeinterface.NativeInput.WiimoteButton
import dev.dfd.fractal.settings.input.controller.AutoControllerMapping
import dev.dfd.fractal.settings.input.controller.InputMapper

/**
 * Jogar com o celular: enquanto o jogo está aberto, o segundo controle do console, e os seguintes se forem mais pessoas, vira um Wii Remote, que é o celular na mão de
 * cada uma. O primeiro continua sendo o GamePad, com a tela de toque. Um controle de verdade aperta os botões de quem está com o celular, ou é o jogador
 * seguinte, como a pessoa escolheu. Vale só para esta abertura: os controles da pessoa não mudam.
 */
object Movimento : app.forja.movimento.Console {
    private const val VAGA = 1   // a do primeiro jogador; a do segundo vem depois
    private const val CELULAR = "forja-celular"
    private const val GAMEPAD = "forja-gamepad"
    private const val PRO = "forja-pro"

    @Volatile var ativo = false
        private set
    private var tela: JogoWiiU? = null
    private var e: ComCelular.Escolha? = null
    private var cena: CenaCelular? = null
    private val g = FloatArray(3)

    private fun nome(j: Int) = if (j == 0) CELULAR else "$CELULAR-${j + 1}"

    /** Os controles ligados ao aparelho, com os celulares junto quando estão em uso */
    @JvmStatic
    fun controles(): Array<NativeInput.ControllerInfo> {
        val l = listGameControllers().map { it.toControllerInfo() }
        return (if (ativo) l + (0 until e!!.pessoas).map { NativeInput.ControllerInfo(-77 - it, nome(it), "Celular ${it + 1}", hasRumble = false, hasMotion = true) } else l).toTypedArray()
    }

    /** O controle de cada jogador aperta os botões do Wii Remote dele, nos menus e no jogo; os que sobram são os jogadores seguintes. Nada disto fica guardado */
    @JvmStatic
    fun mapeia(c: Context) {
        val x = e
        if (!ativo || x == null) return
        fun tem(vaga: Int, d: InputDevice) = d.descriptor in NativeInput.getMappedControllerDescriptors(vaga)
        var mudou = false
        for (d in AutoControllerMapping.listAutoMappableControllers()) {
            val j = Controles.vaga(d.id)
            if (j < 0) continue
            val vaga = VAGA + if (x.ajuda) j else x.pessoas + j
            if (vaga >= NativeInput.MAX_CONTROLLERS || tem(vaga, d)) continue
            // um controle é de um jogador só; a vaga 0 é o GamePad, com a tela de toque
            for (v in VAGA until NativeInput.MAX_CONTROLLERS) if (tem(v, d)) for (b in NativeInput.getControllerMappings(v).keys.toList()) NativeInput.clearControllerMapping(v, b)
            if (vaga >= VAGA + x.pessoas && !(NativeInput.saveControllerTypeProfile(PRO, NativeInput.EmulatedControllerType.PRO) && NativeInput.useControllerProfileInRunningGame(vaga, PRO))) continue
            if (InputMapper.mapAllInputs(d.id, vaga, AutoControllerMapping.defaultLayout(c)) > 0) mudou = true
        }
        if (mudou) NativeInput.setControllers(controles())   // só assim o motor passa a ouvir um controle que ligou no meio do jogo
    }

    /** O jogo ligou */
    fun comecou(a: JogoWiiU) {
        if (ativo) return
        val x = ComCelular.escolha(a, Console.WIIU, a.chave, a.intent.getStringExtra(Contrato.NOME)) ?: return
        val feito = runCatching {
            // o primeiro é o GamePad, também se um ajuste antigo deste jogo o trocou: um Pro ali tomaria do Wii Remote o lugar de primeiro controle sem fio
            if (NativeInput.getControllerType(0) != NativeInput.EmulatedControllerType.VPAD && NativeInput.saveControllerTypeProfile(GAMEPAD, NativeInput.EmulatedControllerType.VPAD)) NativeInput.useControllerProfileInRunningGame(0, GAMEPAD)
            (0 until x.pessoas).all { NativeInput.saveControllerTypeProfile(nome(it), NativeInput.EmulatedControllerType.WIIMOTE) && NativeInput.useControllerProfileInRunningGame(VAGA + it, nome(it)) }
        }.getOrElse { Log.w("Forja", "movimento", it); false }
        if (!feito) { a.avisa("O celular não entrou como controle neste jogo"); return }
        e = x
        ativo = true
        tela = a
        for (j in 0 until x.pessoas) NativeInput.setControllerSettings(VAGA + j, nome(j), "Celular ${j + 1}", NativeInput.ControllerSettings(motion = true))
        mapeia(a)
        NativeInput.setControllers(controles())
        Log.i("Forja", "movimento: Wii U, ${x.pessoas} com celular, tipos ${(0..x.pessoas + 1).map { NativeInput.getControllerType(it) }}, controle ${if (x.ajuda) "ajuda" else "outro jogador"}")
        cena = CenaCelular(a, x, a.intent.getStringExtra(Contrato.NOME) ?: "", this)
        if (Ponto.noMenu) menu(true)
        if (a.naFrente) volta()
    }

    fun menu(aberto: Boolean) { cena?.menu(aberto) }
    fun volta() { cena?.volta() }
    fun para() { cena?.para() }

    override fun manda(j: Celulares, nanos: Long) {
        for (i in 0 until j.quantos()) {
            j.le(i, nanos, g)
            // o motor troca o sinal do primeiro eixo; o giro ele ainda não entrega aos jogos
            NativeInput.onControllerMotion(nome(i), nanos, 0f, 0f, 0f, -g[0], g[1], g[2])
        }
    }
    override fun desenho() = Recado.WIIU
    override fun ligados(l: BooleanArray) {}
    override fun celular(jogador: Int, antes: Int, agora: Int, x: Float, y: Float) { for ((bit, c) in DO_CELULAR) if ((antes xor agora) and bit != 0) NativeInput.onOverlayButton(VAGA + jogador, c, agora and bit != 0) }
    private val DO_CELULAR = listOf(Recado.A to WiimoteButton.A, Recado.B to WiimoteButton.B, Recado.UM to WiimoteButton.ONE, Recado.DOIS to WiimoteButton.TWO, Recado.MENOS to WiimoteButton.MINUS, Recado.MAIS to WiimoteButton.PLUS,
        Recado.CASA to WiimoteButton.HOME, Recado.CIMA to WiimoteButton.UP, Recado.BAIXO to WiimoteButton.DOWN, Recado.ESQUERDA to WiimoteButton.LEFT, Recado.DIREITA to WiimoteButton.RIGHT)
}
