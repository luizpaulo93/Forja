// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.dolphin

import org.dolphinemu.dolphinemu.features.input.model.ControllerInterface
import org.dolphinemu.dolphinemu.features.input.model.InputOverrider
import org.dolphinemu.dolphinemu.features.input.model.InputOverrider.ControlId

/**
 * A entrada de movimento para quem não é um sensor nem um controle, como a câmera. Tudo aqui é do Wii Remote do primeiro jogador, e só vale com o ajuste
 * Movimento em Automático (sem giroscópio no controle) ou em Mexer o aparelho.
 *
 * Uso: liga(true), depois sensores(...) ou ponteiro(...) a cada leitura, na linha que for, e liga(false) no fim.
 */
object Movimento {
    private const val APARELHO = "Android/0/Device Sensors"
    /** Enquanto true, os sensores do próprio aparelho não falam com o jogo */
    @Volatile @JvmField var deFora = false
    private var ponteiro = false

    fun liga(sim: Boolean) {
        deFora = sim
        if (!sim) { sensores(0f, 0f, 9.81f, 0f, 0f, 0f); solta() }
    }

    /**
     * Como o Android mede, com a pessoa segurando o Wii Remote apontado para a TV: x para a direita, y para a frente, z para cima.
     * Aceleração em m/s², com a gravidade junto (parado é 0, 0, 9,81), e giro em rad/s.
     */
    fun sensores(ax: Float, ay: Float, az: Float, gx: Float, gy: Float, gz: Float) {
        fun manda(n: String, v: Float) { ControllerInterface.dispatchSensorEvent(APARELHO, n, v) }
        manda("Accel Right", ax); manda("Accel Left", ax)
        manda("Accel Forward", ay); manda("Accel Backward", ay)
        manda("Accel Up", az); manda("Accel Down", az)
        manda("Gyro Pitch Up", gx); manda("Gyro Pitch Down", gx)
        manda("Gyro Roll Right", gy); manda("Gyro Roll Left", gy)
        manda("Gyro Yaw Left", gz); manda("Gyro Yaw Right", gz)
    }

    /** Onde o Wii Remote aponta: x e y de -1 a 1, com 0, 0 no meio da tela */
    fun ponteiro(x: Double, y: Double) {
        if (!ponteiro) { ponteiro = true; InputOverrider.registerWii(0) }
        InputOverrider.setControlState(0, ControlId.WIIMOTE_IR_X, x)
        InputOverrider.setControlState(0, ControlId.WIIMOTE_IR_Y, y)
    }

    /** Um botão do Wii Remote ou do Nunchuk: ControlId.WIIMOTE_A_BUTTON e os outros. 1 apertado, 0 solto */
    fun botao(qual: Int, valor: Double) {
        if (!ponteiro) { ponteiro = true; InputOverrider.registerWii(0) }
        InputOverrider.setControlState(0, qual, valor)
    }

    private fun solta() {
        if (!ponteiro) return
        InputOverrider.clearControlState(0, ControlId.WIIMOTE_IR_X)
        InputOverrider.clearControlState(0, ControlId.WIIMOTE_IR_Y)
    }
}
