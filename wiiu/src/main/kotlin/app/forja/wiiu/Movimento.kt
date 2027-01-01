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
import dev.dfd.fractal.nativeinterface.NativeInput.ProButton
import dev.dfd.fractal.nativeinterface.NativeInput.VPADButton
import dev.dfd.fractal.nativeinterface.NativeInput.WiimoteButton
import dev.dfd.fractal.settings.input.controller.AutoControllerMapping
import dev.dfd.fractal.settings.input.controller.InputMapper

/**
 * Jogar com o celular: enquanto o jogo está aberto, o segundo controle do console, e os seguintes se forem mais pessoas, vira um Wii Remote, que é o celular na mão de
 * cada uma. O primeiro continua sendo o GamePad, com a tela de toque. Um controle de verdade aperta os botões de quem está com o celular, ou é o jogador
 * seguinte, como a pessoa escolheu. Num jogo sem movimento, o primeiro celular é o próprio GamePad, com todos os botões, e os seguintes são Pro Controllers. Vale só para esta abertura: os controles da pessoa não mudam.
 */
object Movimento : app.forja.movimento.Console {
    /** A do primeiro jogador; a do segundo vem depois. Com movimento, a 0 continua a ser o GamePad, com a tela de toque */
    private val vaga0 get() = if (e?.completo == true) 0 else 1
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
        return (if (ativo && !e!!.completo) l + (0 until e!!.pessoas).map { NativeInput.ControllerInfo(-77 - it, nome(it), "Celular ${it + 1}", hasRumble = false, hasMotion = true) } else l).toTypedArray()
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
            val vaga = vaga0 + if (x.ajuda) j else x.pessoas + j
            if (vaga >= NativeInput.MAX_CONTROLLERS || tem(vaga, d)) continue
            // um controle é de um jogador só
            for (v in vaga0 until NativeInput.MAX_CONTROLLERS) if (tem(v, d)) for (b in NativeInput.getControllerMappings(v).keys.toList()) NativeInput.clearControllerMapping(v, b)
            if (vaga >= vaga0 + x.pessoas && !pro(vaga)) continue
            if (InputMapper.mapAllInputs(d.id, vaga, AutoControllerMapping.defaultLayout(c)) > 0) mudou = true
        }
        if (mudou) NativeInput.setControllers(controles())   // só assim o motor passa a ouvir um controle que ligou no meio do jogo
    }

    private fun pro(vaga: Int) = NativeInput.saveControllerTypeProfile(PRO, NativeInput.EmulatedControllerType.PRO) && NativeInput.useControllerProfileInRunningGame(vaga, PRO)

    // ---- Ligar e desligar com o jogo aberto ----

    /** Como cada vaga estava antes do celular: o tipo, com os botões num perfil guardado à parte */
    private var antes: IntArray? = null
    private fun guarda() {
        antes = IntArray(NativeInput.MAX_CONTROLLERS) { v ->
            val t = NativeInput.getControllerType(v)
            if (t != NativeInput.EmulatedControllerType.DISABLED) NativeInput.saveControllerProfile(v, "forja-antes-$v")
            t
        }
    }
    private fun devolve() {
        val l = antes ?: return
        antes = null
        for (v in l.indices) {
            if (l[v] != NativeInput.EmulatedControllerType.DISABLED) NativeInput.useControllerProfileInRunningGame(v, "forja-antes-$v")
            else if (NativeInput.getControllerType(v) != l[v]) NativeInput.setControllerType(v, l[v])
        }
    }
    /** A linha do menu do jogo */
    fun noMenu() { val a = Ponto.tela ?: return; ComCelular.noMenu(a, Console.WIIU, a.chave, a.intent.getStringExtra(Contrato.NOME)) { muda(a) } }
    fun resumo(): String { val a = Ponto.tela ?: return ""; return ComCelular.resumo(a, Console.WIIU, a.chave, a.intent.getStringExtra(Contrato.NOME)) }
    private fun muda(a: JogoWiiU) {
        cena?.fecha(); cena = null
        if (ativo) {
            ativo = false; e = null
            runCatching { devolve() }.onFailure { Log.w("Forja", "movimento", it) }
            NativeInput.setControllers(controles())
        }
        comecou(a)
        if (!ativo) AutoControllerMapping.mapConnectedControllers(a)
    }

    /** O jogo ligou */
    fun comecou(a: JogoWiiU) {
        if (ativo) return
        val x = ComCelular.escolha(a, Console.WIIU, a.chave, a.intent.getStringExtra(Contrato.NOME)) ?: return
        val feito = runCatching {
            guarda()
            // o primeiro é o GamePad, também se um ajuste antigo deste jogo o trocou: um Pro ali tomaria do Wii Remote o lugar de primeiro controle sem fio
            if (NativeInput.getControllerType(0) != NativeInput.EmulatedControllerType.VPAD && NativeInput.saveControllerTypeProfile(GAMEPAD, NativeInput.EmulatedControllerType.VPAD)) NativeInput.useControllerProfileInRunningGame(0, GAMEPAD)
            if (x.completo) (1 until x.pessoas).all { pro(it) } else (0 until x.pessoas).all { NativeInput.saveControllerTypeProfile(nome(it), NativeInput.EmulatedControllerType.WIIMOTE) && NativeInput.useControllerProfileInRunningGame(1 + it, nome(it)) }
        }.getOrElse { Log.w("Forja", "movimento", it); false }
        if (!feito) { a.avisa("O celular não entrou como controle neste jogo"); return }
        e = x
        ativo = true
        tela = a
        if (!x.completo) for (j in 0 until x.pessoas) NativeInput.setControllerSettings(1 + j, nome(j), "Celular ${j + 1}", NativeInput.ControllerSettings(motion = true))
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
        if (e?.completo != false) { giraOGamePad(j, nanos); return }
        for (i in 0 until j.quantos()) {
            j.le(i, nanos, g)
            // o motor troca o sinal do primeiro eixo; o giro ele ainda não entrega aos jogos
            NativeInput.onControllerMotion(nome(i), nanos, 0f, 0f, 0f, -g[0], g[1], g[2])
        }
    }
    private val m = FloatArray(6)
    @Volatile private var girando = false
    /** O primeiro celular é o GamePad, com a força e o giro dele. O motor quer a força em g e o giro em rad/s, nos eixos da tela deitada, com a posição de quem joga virada para a que mira reto: é como o celular já manda */
    private fun giraOGamePad(j: Celulares, nanos: Long) {
        if (!j.ligado(0)) { if (girando) { girando = false; NativeInput.setDeviceMotionEnabled(false) }; return }
        if (!girando) { girando = true; NativeInput.setDeviceMotionEnabled(true); NativeInput.resetDeviceMotion(); Log.i("Forja", "movimento: o giro do celular é o do GamePad") }
        j.direto(0, nanos, m)
        NativeInput.onDeviceMotion(nanos, m[3], m[4], m[5], m[0] / G, m[1] / G, m[2] / G)
    }
    private const val G = 9.80665f
    override fun maisUm() { val a = tela ?: return; ComCelular.maisUm(a, Console.WIIU, a.chave, a.intent.getStringExtra(Contrato.NOME)); muda(a) }
    override val naHora get() = e?.completo == true
    override fun desenho() = if (e?.completo == true) Recado.GAMEPAD else Recado.WIIU
    override fun ligados(l: BooleanArray) {}
    override fun celular(jogador: Int, antes: Int, agora: Int, x: Float, y: Float, x2: Float, y2: Float) {
        val inteiro = e?.completo == true
        val vaga = vaga0 + jogador
        for ((bit, c) in if (!inteiro) DO_CELULAR else if (vaga == 0) DO_GAMEPAD else DO_PRO) if ((antes xor agora) and bit != 0) NativeInput.onOverlayButton(vaga, c, agora and bit != 0)
        if (!inteiro) return
        val v = floatArrayOf(x, y, x2, y2)
        val l = if (vaga == 0) intArrayOf(VPADButton.STICKL_UP, VPADButton.STICKR_UP) else intArrayOf(ProButton.STICKL_UP, ProButton.STICKR_UP)
        for (i in 0..1) {
            val ax = v[2 * i]; val ay = v[2 * i + 1]
            if (ax == alavancas[jogador][2 * i] && ay == alavancas[jogador][2 * i + 1]) continue
            alavancas[jogador][2 * i] = ax; alavancas[jogador][2 * i + 1] = ay
            // na ordem do motor: cima, baixo, esquerda, direita
            for ((d, q) in floatArrayOf(ay, -ay, -ax, ax).withIndex()) NativeInput.onOverlayAxis(vaga, l[i] + d, maxOf(0f, q))
        }
    }
    private val alavancas = Array(4) { FloatArray(4) }
    private val DO_GAMEPAD = listOf(Recado.A to VPADButton.A, Recado.B to VPADButton.B, Recado.UM to VPADButton.X, Recado.DOIS to VPADButton.Y, Recado.C to VPADButton.L, Recado.Z to VPADButton.R, Recado.ZL to VPADButton.ZL, Recado.ZR to VPADButton.ZR,
        Recado.MENOS to VPADButton.MINUS, Recado.MAIS to VPADButton.PLUS, Recado.CLIQUE to VPADButton.STICKL, Recado.CLIQUE2 to VPADButton.STICKR, Recado.CIMA to VPADButton.UP, Recado.BAIXO to VPADButton.DOWN, Recado.ESQUERDA to VPADButton.LEFT, Recado.DIREITA to VPADButton.RIGHT)
    private val DO_PRO = listOf(Recado.A to ProButton.A, Recado.B to ProButton.B, Recado.UM to ProButton.X, Recado.DOIS to ProButton.Y, Recado.C to ProButton.L, Recado.Z to ProButton.R, Recado.ZL to ProButton.ZL, Recado.ZR to ProButton.ZR,
        Recado.MENOS to ProButton.MINUS, Recado.MAIS to ProButton.PLUS, Recado.CLIQUE to ProButton.STICKL, Recado.CLIQUE2 to ProButton.STICKR, Recado.CIMA to ProButton.UP, Recado.BAIXO to ProButton.DOWN, Recado.ESQUERDA to ProButton.LEFT, Recado.DIREITA to ProButton.RIGHT)
    private val DO_CELULAR = listOf(Recado.A to WiimoteButton.A, Recado.B to WiimoteButton.B, Recado.UM to WiimoteButton.ONE, Recado.DOIS to WiimoteButton.TWO, Recado.MENOS to WiimoteButton.MINUS, Recado.MAIS to WiimoteButton.PLUS,
        Recado.CASA to WiimoteButton.HOME, Recado.CIMA to WiimoteButton.UP, Recado.BAIXO to WiimoteButton.DOWN, Recado.ESQUERDA to WiimoteButton.LEFT, Recado.DIREITA to WiimoteButton.RIGHT)
}
