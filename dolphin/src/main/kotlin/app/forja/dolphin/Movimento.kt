// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.dolphin

import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import app.forja.core.Pastas.Console
import app.forja.core.controle.Controles as Ordem
import app.forja.core.movimento.Jogadores
import app.forja.movimento.CartaoMovimento.Botao
import app.forja.movimento.CenaMovimento
import app.forja.tela.Camera
import org.dolphinemu.dolphinemu.features.input.model.ControllerInterface
import org.dolphinemu.dolphinemu.features.input.model.InputOverrider
import org.dolphinemu.dolphinemu.features.input.model.InputOverrider.ControlId
import kotlin.math.abs

/**
 * Jogar com o corpo nos jogos de Wii: cada pessoa na frente da câmera segura um Wii Remote com o MotionPlus, ou um com o Nunchuk na outra mão. O movimento entra por
 * eixos a mais no aparelho "Device Sensors" do motor ([EIXOS]), que [Controles] liga ao acelerômetro e ao giroscópio de cada Wii Remote; a mira e os botões, pelo
 * mesmo caminho dos botões da tela.
 */
object Movimento : CenaMovimento.Console {
    private const val APARELHO = "Android/0/Device Sensors"
    private val ACELERA = listOf("Right", "Left", "Forward", "Backward", "Up", "Down")
    private val GIRA = listOf("Pitch Up", "Pitch Down", "Roll Right", "Roll Left", "Yaw Left", "Yaw Right")
    /**
     * Seis eixos de aceleração e seis de giro para cada mão do controle, mais seis de aceleração para o Nunchuk, e dois para o quanto o controle está girado em volta da
     * linha para onde aponta. Esse giro vai pela inclinação do motor, que o põe na gravidade e nos pontos da mira: o jogo larga a mira quando os dois não batem. O segundo de cada par é o lado negativo do mesmo valor */
    @JvmField val EIXOS: List<String> = (1..2).flatMap { j -> ACELERA.map { "Cam$j Accel $it" } + GIRA.map { "Cam$j Gyro $it" } + ACELERA.map { "Cam$j Nunchuk $it" } + listOf("Cam$j Tilt Right", "Cam$j Tilt Left") }

    /** O que vale nesta abertura. null: sem câmera */
    @Volatile var escolha: Camera.Escolha? = null
        private set
    private var cena: CenaMovimento? = null
    private var tela: JogoDolphin? = null
    private val m = FloatArray(7)
    private val p = FloatArray(2)
    private val mirando = BooleanArray(2)
    /** O dedo na tela aponta no lugar da mão, até um pouco depois de sair dela */
    @Volatile private var dedo = 0L
    /** O direcional direito do controle de cada um também, para escolher nos menus */
    private val alavanca = LongArray(2)

    /** Antes de o motor ligar, para os controles já nascerem certos */
    fun prepara(a: JogoDolphin, nome: String) {
        val x = if (SoDoJogo.console == Console.WII) Camera.escolha(a, Console.WII, a.chave, nome) else null
        if (x != null && !Camera.pode(a)) { a.avisa("O Forja está sem a permissão da câmera. Ligue de novo Jogar com a câmera, na página do jogo"); return }
        escolha = x
        tela = a
    }

    /** O jogo já roda */
    fun comecou(naFrente: Boolean, menu: Boolean) {
        val a = tela ?: return
        val x = escolha ?: return
        if (cena != null) return
        registra()
        Log.i("Forja", "movimento: Wii, ${x.pessoas} na câmera, mãos ${x.direita.map { if (it) "direita" else "esquerda" }}, ${if (x.nunchuk) "com Nunchuk" else "sem Nunchuk"}, controle ${if (x.ajuda) "ajuda" else "outro jogador"}")
        cena = CenaMovimento(a, x, BOTOES, this).also { it.menu(menu); if (naFrente) it.volta() }
    }
    /** Os botões da tela, ao sumirem ou voltarem, levam junto a mira e os botões do primeiro jogador da câmera */
    fun registra() { cena?.outraMao = Controles.nunchuk() == true; alavanca.fill(0); for (j in 0 until (escolha?.pessoas ?: 0)) InputOverrider.registerWii(j) }
    fun menu(aberto: Boolean) { cena?.menu(aberto) }
    fun volta() { cena?.volta() }
    fun para() { dedo = 0; cena?.para() }
    /** Um dedo parado não manda nada, então vale do toque até ele sair, e mais um pouco */
    fun tocou(e: MotionEvent) { dedo = if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) SystemClock.elapsedRealtime() else Long.MAX_VALUE }
    /** Um controle de verdade mexeu: se foi o direcional direito, a mira é dele por um instante */
    fun mexeu(e: MotionEvent) {
        val x = escolha ?: return
        if (!x.ajuda || e.source and InputDevice.SOURCE_JOYSTICK != InputDevice.SOURCE_JOYSTICK) return
        val d = e.device ?: return
        val eixos = if (d.getMotionRange(MotionEvent.AXIS_Z) != null && d.getMotionRange(MotionEvent.AXIS_RZ) != null) intArrayOf(MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ) else intArrayOf(MotionEvent.AXIS_RX, MotionEvent.AXIS_RY)
        val j = Ordem.vaga(d.id)
        if (j !in 0 until x.pessoas) return
        // seguro parado num canto, ele não manda nada: vale até voltar ao meio, e mais um pouco
        if (eixos.any { abs(e.getAxisValue(it)) > .15f }) { if (alavanca[j] != Long.MAX_VALUE) Log.i("Forja", "movimento: a mira do jogador ${j + 1} é do direcional"); alavanca[j] = Long.MAX_VALUE }
        else if (alavanca[j] == Long.MAX_VALUE) { alavanca[j] = SystemClock.elapsedRealtime(); Log.i("Forja", "movimento: a mira do jogador ${j + 1} volta para a mão") }
    }
    /** O motor refez os controles, e o direcional vale zero até mexer de novo: a mira volta para a mão em vez de ficar presa no meio */
    fun refeitos() { alavanca.fill(0) }

    /** Uma vez, no registro: o que saiu daqui e o que o motor lê nos mesmos eixos */
    private fun confere() = runCatching {
        val l = ControllerInterface.getDevice(APARELHO)?.getInputs()?.filter { it.getName().startsWith("Cam1") || it.getName().startsWith("Cam2 Accel") }?.take(20)
        Log.i("Forja", "movimento: mando ${m.joinToString { "%.2f".format(it) }}, o motor lê ${l?.joinToString { "%.2f".format(it.getState()) }}")
    }
    private var primeira = 0L

    override fun manda(j: Jogadores, nanos: Long) {
        if (primeira == 0L) primeira = nanos else if (primeira > 0 && nanos - primeira > 20_000_000_000L) { primeira = -1; confere() }
        for (i in 0 until j.quantos()) {
            var e = i * 20
            fun par(v: Float) { repeat(2) { ControllerInterface.poeEixo(APARELHO, EIXOS[e++], v) } }
            j.sensoresSemRolar(i, nanos, m)
            for (k in 0..5) par(m[k])
            // com a mira no dedo ou no direcional, a mão pode estar de qualquer jeito: o jogo recebe o controle com os botões para cima, e não perde a mira
            val agora = SystemClock.elapsedRealtime()
            val dela = !(i == 0 && agora - dedo < 1500) && agora - alavanca[i] >= 1500
            e = i * 20 + 18; par(if (dela) (m[6] / Math.PI).toFloat() else 0f)
            if (Controles.nunchuk() == true) { e = i * 20 + 12; j.outraMao(i, nanos, m); for (k in 0..2) par(m[k]) }
            if (i == 0 && agora - dedo < 1500) continue
            val mira = dela && j.aponta(i, nanos, p)
            if (mira) {
                InputOverrider.setControlState(i, ControlId.WIIMOTE_IR_X, p[0].toDouble())
                InputOverrider.setControlState(i, ControlId.WIIMOTE_IR_Y, p[1].toDouble())
            } else if (mirando[i]) {
                InputOverrider.clearControlState(i, ControlId.WIIMOTE_IR_X)
                InputOverrider.clearControlState(i, ControlId.WIIMOTE_IR_Y)
            }
            mirando[i] = mira
        }
    }

    override fun botao(jogador: Int, codigo: Int, aperta: Boolean) {
        // solto, o botão volta a ser do controle de verdade, se houver um
        if (aperta) InputOverrider.setControlState(jogador, codigo, 1.0) else InputOverrider.clearControlState(jogador, codigo)
    }
    override fun gesto(jogador: Int, b: Boolean, aperta: Boolean) = botao(jogador, if (b) ControlId.WIIMOTE_B_BUTTON else ControlId.WIIMOTE_A_BUTTON, aperta)

    private val BOTOES = listOf(Botao("◀", "Esquerda", ControlId.WIIMOTE_DPAD_LEFT), Botao("▲", "Cima", ControlId.WIIMOTE_DPAD_UP), Botao("▼", "Baixo", ControlId.WIIMOTE_DPAD_DOWN), Botao("▶", "Direita", ControlId.WIIMOTE_DPAD_RIGHT),
        Botao("A", "A", ControlId.WIIMOTE_A_BUTTON), Botao("B", "B", ControlId.WIIMOTE_B_BUTTON), Botao("1", "Um", ControlId.WIIMOTE_ONE_BUTTON), Botao("2", "Dois", ControlId.WIIMOTE_TWO_BUTTON),
        Botao("−", "Menos", ControlId.WIIMOTE_MINUS_BUTTON), Botao("+", "Mais", ControlId.WIIMOTE_PLUS_BUTTON))
}
