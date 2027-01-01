// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.dolphin

import android.util.Log
import app.forja.core.Pastas.Console
import app.forja.core.celular.Celulares
import app.forja.core.celular.Pegada
import app.forja.core.celular.Recado
import app.forja.movimento.CenaCelular
import app.forja.tela.ComCelular
import org.dolphinemu.dolphinemu.features.input.model.ControllerInterface
import org.dolphinemu.dolphinemu.features.input.model.InputOverrider
import org.dolphinemu.dolphinemu.features.input.model.InputOverrider.ControlId

/**
 * Jogar com o celular. No GameCube ele é o controle do console, só com botões e direcionais. Nos jogos de Wii, cada pessoa segura um, que vira um Wii Remote com o MotionPlus, e com o Nunchuk na tela dele se ela quiser. O movimento e a mira entram por
 * eixos a mais no aparelho "Device Sensors" do motor ([EIXOS]), que [Controles] liga a cada Wii Remote; os botões, pelo mesmo caminho dos botões da tela.
 */
object Movimento : app.forja.movimento.Console {
    private const val APARELHO = "Android/0/Device Sensors"
    private val ACELERA = listOf("Right", "Left", "Forward", "Backward", "Up", "Down")
    val PONTOS = listOf("P1X", "P1Y", "P1Size", "P2X", "P2Y", "P2Size")
    private val GIRA = listOf("Pitch Up", "Pitch Down", "Roll Right", "Roll Left", "Yaw Left", "Yaw Right")
    /**
     * Seis eixos de aceleração e seis de giro para cada jogador, mais seis de aceleração para o Nunchuk. O segundo de cada par é o lado negativo do mesmo valor. Os seis últimos
     * pares são os dois pontos da barra de sensores, como a câmera de um Wii Remote os vê. O nome Cam fica: está nos controles que a pessoa já guardou
     */
    @JvmField val EIXOS: List<String> = (1..4).flatMap { j -> ACELERA.map { "Cam$j Accel $it" } + GIRA.map { "Cam$j Gyro $it" } + ACELERA.map { "Cam$j Nunchuk $it" } + PONTOS.flatMap { listOf("Cam$j $it", "Cam$j $it Menos") } }
    private val POR_JOGADOR = EIXOS.size / 4
    /** O celular de cada jogador está ligado: o Wii Remote dele aponta pelos pontos, e não pelo dedo */
    @Volatile private var ligado = BooleanArray(4)
    fun celular(j: Int) = ligado[j]

    /** O que vale nesta abertura. null: sem celular */
    @Volatile var escolha: ComCelular.Escolha? = null
        private set
    private var cena: CenaCelular? = null
    private var nome = ""
    private var tela: JogoDolphin? = null
    private val m = FloatArray(6)
    private val pegadas = Array(4) { Pegada() }
    private val lados = IntArray(4)

    /** Antes de o motor ligar, para os controles já nascerem certos */
    fun prepara(a: JogoDolphin, nome: String) {
        escolha = ComCelular.escolha(a, SoDoJogo.console, a.chave, nome)
        tela = a; this.nome = nome
    }

    /** A pessoa ligou, desligou ou mudou o celular no menu, com o jogo aberto */
    fun muda(naFrente: Boolean, menu: Boolean) {
        val a = tela ?: return
        cena?.fecha(); cena = null
        for (j in 0 until (escolha?.pessoas ?: 0)) if (noWii) InputOverrider.unregisterWii(j) else InputOverrider.unregisterGameCube(j)
        ligado = BooleanArray(4)
        prepara(a, nome)
        Controles.esqueceTroca()
        a.celularMudou()
        comecou(naFrente, menu)
    }
    private val noWii get() = SoDoJogo.console == Console.WII

    /** O jogo já roda */
    fun comecou(naFrente: Boolean, menu: Boolean) {
        val a = tela ?: return
        val x = escolha ?: return
        if (cena != null) return
        registra()
        Log.i("Forja", "movimento: ${if (noWii) "Wii" else "GameCube"}, ${x.pessoas} com celular, ${if (x.danca) "dança" else "sem dança"}, ${if (x.nunchuk) "com Nunchuk" else "sem Nunchuk"}, controle ${if (x.ajuda) "ajuda" else "outro jogador"}")
        cena = CenaCelular(a, x, nome, this).also { it.menu(menu); if (naFrente) it.volta() }
    }
    /** Os botões da tela, ao sumirem ou voltarem, levam junto os botões de quem está com o celular */
    fun registra() { cena?.refaz(); for (j in 0 until (escolha?.pessoas ?: 0)) if (noWii) InputOverrider.registerWii(j) else InputOverrider.registerGameCube(j) }
    fun menu(aberto: Boolean) { cena?.menu(aberto) }
    fun volta() { cena?.volta() }
    fun para() { cena?.para() }

    override fun desenho() = if (!noWii) Recado.GAMECUBE else if (Controles.nunchuk() == true) Recado.WII_NUNCHUK else Recado.WII
    override fun ligados(l: BooleanArray) {
        val novo = BooleanArray(4) { it < l.size && l[it] }
        if (novo.contentEquals(ligado)) return
        ligado = novo
        tela?.celularMudou()
    }
    private val pontos = FloatArray(6)
    private val parado = FloatArray(6).also { it[2] = 9.80665f }
    private val alavancaDoToque = BooleanArray(4)
    /** O que já está em cada eixo: com quatro celulares, mandar só o que mudou poupa dezenas de milhares de chamadas por segundo. De meio em meio segundo vai tudo de novo */
    private val noEixo = FloatArray(EIXOS.size) { Float.NaN }
    private var tudoDeNovo = 0L

    /** No GameCube não há medida a esperar: o botão vai ao jogo assim que chega */
    override val naHora get() = !noWii

    private fun poe(j: Int, c: Int, v: Float) { if (v != 0f) InputOverrider.setControlState(j, c, v.toDouble()) else InputOverrider.clearControlState(j, c) }
    private val alavancas = Array(4) { FloatArray(4) }
    private fun doGameCube(j: Int, antes: Int, agora: Int, vararg v: Float) {
        for ((bit, cs) in DO_GAMECUBE) if ((antes xor agora) and bit != 0) for (c in cs) poe(j, c, if (agora and bit != 0) 1f else 0f)
        for (i in 0..3) if (v[i] != alavancas[j][i]) { alavancas[j][i] = v[i]; poe(j, ControlId.GCPAD_MAIN_STICK_X + i, v[i]) }
    }

    override fun celular(jogador: Int, antes: Int, agora: Int, x: Float, y: Float, x2: Float, y2: Float) {
        if (!noWii) { doGameCube(jogador, antes, agora, x, y, x2, y2); return }
        for ((bit, c) in DO_CELULAR) if ((antes xor agora) and bit != 0) {
            // solto, o botão volta a ser do controle de verdade, se houver um
            if (agora and bit != 0) InputOverrider.setControlState(jogador, c, 1.0) else InputOverrider.clearControlState(jogador, c)
        }
        val mexe = x != 0f || y != 0f
        if (mexe) { InputOverrider.setControlState(jogador, ControlId.NUNCHUK_STICK_X, x.toDouble()); InputOverrider.setControlState(jogador, ControlId.NUNCHUK_STICK_Y, y.toDouble()) }
        else if (alavancaDoToque[jogador]) { InputOverrider.clearControlState(jogador, ControlId.NUNCHUK_STICK_X); InputOverrider.clearControlState(jogador, ControlId.NUNCHUK_STICK_Y) }
        alavancaDoToque[jogador] = mexe
    }
    /** Os sensores do celular como são, e os pontos da barra. Numa dança, a pegada os gira. Sem celular, o Wii Remote fica deitado e parado */
    override fun manda(j: Celulares, nanos: Long) {
        if (!noWii) return
        if (nanos - tudoDeNovo > 500_000_000L) { tudoDeNovo = nanos; noEixo.fill(Float.NaN) }
        for (i in 0 until j.quantos()) {
            var e = i * POR_JOGADOR
            fun par(v: Float) { repeat(2) { if (noEixo[e] != v) { noEixo[e] = v; ControllerInterface.poeEixo(APARELHO, EIXOS[e], v) }; e++ } }
            if (j.ligado(i)) {
                j.sensores(i, nanos, m); j.barra(i, nanos, pontos)
                if (escolha?.danca == true) {
                    val g = pegadas[i]; if (g.arruma(nanos, m, pontos)) j.alinha(i)
                    if (g.lado() != lados[i]) { lados[i] = g.lado(); Log.i("Forja", "movimento: o celular ${i + 1} ${when (g.lado()) { 0 -> "aponta"; 1 -> "dança, na mão direita"; else -> "dança, na mão esquerda" }}") }
                }
            } else { parado.copyInto(m); pontos.fill(0f) }
            for (k in 0..5) par(m[k])
            j.outraMao(i, nanos, m)
            for (k in 0..2) par(m[k])
            for (v in pontos) par(v)
        }
    }

    private val DO_GAMECUBE = listOf(Recado.A to intArrayOf(ControlId.GCPAD_A_BUTTON), Recado.B to intArrayOf(ControlId.GCPAD_B_BUTTON), Recado.UM to intArrayOf(ControlId.GCPAD_X_BUTTON), Recado.DOIS to intArrayOf(ControlId.GCPAD_Y_BUTTON),
        Recado.Z to intArrayOf(ControlId.GCPAD_Z_BUTTON), Recado.MAIS to intArrayOf(ControlId.GCPAD_START_BUTTON), Recado.ZL to intArrayOf(ControlId.GCPAD_L_DIGITAL, ControlId.GCPAD_L_ANALOG), Recado.ZR to intArrayOf(ControlId.GCPAD_R_DIGITAL, ControlId.GCPAD_R_ANALOG),
        Recado.CIMA to intArrayOf(ControlId.GCPAD_DPAD_UP), Recado.BAIXO to intArrayOf(ControlId.GCPAD_DPAD_DOWN), Recado.ESQUERDA to intArrayOf(ControlId.GCPAD_DPAD_LEFT), Recado.DIREITA to intArrayOf(ControlId.GCPAD_DPAD_RIGHT))
    private val DO_CELULAR = listOf(Recado.A to ControlId.WIIMOTE_A_BUTTON, Recado.B to ControlId.WIIMOTE_B_BUTTON, Recado.UM to ControlId.WIIMOTE_ONE_BUTTON, Recado.DOIS to ControlId.WIIMOTE_TWO_BUTTON,
        Recado.MENOS to ControlId.WIIMOTE_MINUS_BUTTON, Recado.MAIS to ControlId.WIIMOTE_PLUS_BUTTON, Recado.CASA to ControlId.WIIMOTE_HOME_BUTTON,
        Recado.CIMA to ControlId.WIIMOTE_DPAD_UP, Recado.BAIXO to ControlId.WIIMOTE_DPAD_DOWN, Recado.ESQUERDA to ControlId.WIIMOTE_DPAD_LEFT, Recado.DIREITA to ControlId.WIIMOTE_DPAD_RIGHT,
        Recado.C to ControlId.NUNCHUK_C_BUTTON, Recado.Z to ControlId.NUNCHUK_Z_BUTTON)
}
