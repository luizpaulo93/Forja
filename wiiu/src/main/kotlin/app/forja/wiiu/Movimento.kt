// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.wiiu

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import app.forja.core.Contrato
import app.forja.core.movimento.AchaCorpo
import app.forja.core.movimento.MaoEmControle
import app.forja.tela.Camera
import dev.dfd.fractal.common.android.inputdevice.listGameControllers
import dev.dfd.fractal.common.android.inputdevice.toControllerInfo
import dev.dfd.fractal.nativeinterface.NativeInput
import dev.dfd.fractal.settings.input.controller.AutoControllerMapping
import dev.dfd.fractal.settings.input.controller.InputMapper

/**
 * Jogar com o corpo: enquanto o jogo está aberto, o segundo controle do console vira um Wii Remote na mão da pessoa, com o movimento que a câmera vê e os botões do
 * controle de verdade, se houver um. O primeiro continua sendo o GamePad, com a tela de toque. Vale só para esta abertura: os controles da pessoa não mudam.
 */
object Movimento {
    private const val VAGA = 1
    private const val CAMERA = "forja-camera"
    private const val GAMEPAD = "forja-gamepad"
    private const val PASSO = 10L   // de quanto em quanto tempo, em ms, o motor recebe o movimento

    @Volatile var ativo = false
        private set
    private var tela: JogoWiiU? = null
    private var mao: MaoEmControle? = null
    private var direita = true
    private var olho: Olho? = null
    private var envia: Thread? = null
    private var cartao: CartaoMovimento? = null

    /** Os controles ligados ao aparelho, com a câmera junto quando ela está em uso */
    @JvmStatic
    fun controles(): Array<NativeInput.ControllerInfo> {
        val l = listGameControllers().map { it.toControllerInfo() }
        return (if (ativo) l + NativeInput.ControllerInfo(-77, CAMERA, "Câmera", hasRumble = false, hasMotion = true) else l).toTypedArray()
    }

    /** Os botões do controle do jogador 1 vão para o Wii Remote da câmera, e não para mais um controle; os outros seguem sendo os outros jogadores */
    @JvmStatic
    fun mapeia(c: Context) {
        if (!ativo) return
        val ja = NativeInput.getMappedControllerDescriptors(VAGA)
        val d = AutoControllerMapping.listAutoMappableControllers().firstOrNull() ?: return
        if (d.descriptor !in ja) InputMapper.mapAllInputs(d.id, VAGA, AutoControllerMapping.defaultLayout(c))
    }

    /** O jogo ligou */
    fun comecou(a: JogoWiiU) {
        if (ativo || !Camera.serve(a.intent.getStringExtra(Contrato.NOME)) || !Camera.ligada(a, a.chave)) return
        if (a.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            a.avisa("O Forja está sem a permissão da câmera. Ligue de novo Jogar com a câmera, na página do jogo")
            return
        }
        val feito = runCatching { 
            // o primeiro é o GamePad, também se um ajuste antigo deste jogo o trocou: um Pro ali tomaria do Wii Remote o lugar de primeiro controle sem fio
            if (NativeInput.getControllerType(0) != NativeInput.EmulatedControllerType.VPAD && NativeInput.saveControllerTypeProfile(GAMEPAD, NativeInput.EmulatedControllerType.VPAD)) NativeInput.useControllerProfileInRunningGame(0, GAMEPAD)
            NativeInput.saveControllerTypeProfile(CAMERA, NativeInput.EmulatedControllerType.WIIMOTE) && NativeInput.useControllerProfileInRunningGame(VAGA, CAMERA)
        }.getOrElse { Log.w("Forja", "movimento", it); false }
        if (!feito) { a.avisa("A câmera não entrou como controle neste jogo"); return }
        ativo = true
        tela = a
        direita = Camera.direita(a, a.chave)
        mao = MaoEmControle(direita)
        NativeInput.setControllerSettings(VAGA, CAMERA, "Câmera", NativeInput.ControllerSettings(motion = true))
        mapeia(a)
        NativeInput.setControllers(controles())
        Log.i("Forja", "movimento: Wii Remote na vaga $VAGA, tipo ${NativeInput.getControllerType(VAGA)}, mão ${if (direita) "direita" else "esquerda"}")
        cartao = CartaoMovimento(a, direita, { b, aperta -> NativeInput.onOverlayButton(VAGA, b, aperta) }, ::volta).also {
            a.addContentView(it, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        }
        if (a.naFrente) volta()
    }

    fun menu(aberto: Boolean) { olho?.descansa = aberto; cartao?.visibility = if (aberto) View.INVISIBLE else View.VISIBLE; if (aberto) mao?.sumiu() }

    /** O jogo voltou para a frente, ou a pessoa pediu para tentar de novo */
    fun volta() {
        val a = tela ?: return
        para()
        val m = mao ?: return
        m.recomeca()
        cartao?.diz(CartaoMovimento.ABRINDO)
        olho = Olho(a, { a.display?.rotation ?: 0 }, { c, t, im ->
            val ve = c != null && MaoEmControle.ve(c, direita)
            if (ve) m.ponto(c!!, t) else m.sumiu()
            cartao?.le(c, ve, im, olho)
        }, { s -> cartao?.falhou(s) }).also { it.descansa = Ponto.noMenu; it.abre() }
        envia = Thread({
            val g = FloatArray(3)
            try {
                while (!Thread.interrupted()) {
                    val t = System.nanoTime()
                    m.le(t, g)
                    // o motor troca o sinal do primeiro eixo; o giro o Just Dance não usa
                    NativeInput.onControllerMotion(CAMERA, t, 0f, 0f, 0f, -g[0], g[1], g[2])
                    Thread.sleep(PASSO)
                }
            } catch (_: InterruptedException) {}
        }, "forja-movimento").apply { start() }
    }

    /** Fora do jogo a câmera fica desligada */
    fun para() {
        olho?.fecha(); olho = null
        envia?.interrupt(); envia = null
    }
}
