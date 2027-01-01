// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.dolphin

import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import app.forja.core.Pastas.Console
import app.forja.core.controle.Controles as Ordem
import app.forja.core.celular.Celulares
import app.forja.core.celular.Juntos
import app.forja.core.celular.Recado
import app.forja.core.movimento.Fonte
import app.forja.core.movimento.Jogadores
import app.forja.movimento.CartaoMovimento.Botao
import app.forja.movimento.Cena
import app.forja.movimento.CenaDupla
import app.forja.movimento.CenaMovimento
import app.forja.tela.Camera
import org.dolphinemu.dolphinemu.features.input.model.ControllerInterface
import org.dolphinemu.dolphinemu.features.input.model.InputOverrider
import org.dolphinemu.dolphinemu.features.input.model.InputOverrider.ControlId
import kotlin.math.abs

/**
 * Jogar com o corpo nos jogos de Wii: cada pessoa na frente da câmera segura um Wii Remote com o MotionPlus, ou um com o Nunchuk na outra mão; ou segura um celular; ou
 * as duas coisas: o corpo faz o movimento, e o celular, o ponteiro e os botões. A câmera nunca leva o ponteiro. O movimento entra por
 * eixos a mais no aparelho "Device Sensors" do motor ([EIXOS]), que [Controles] liga ao acelerômetro e ao giroscópio de cada Wii Remote; os botões, pelo
 * mesmo caminho dos botões da tela.
 */
object Movimento : Cena.Console {
    private const val APARELHO = "Android/0/Device Sensors"
    private val ACELERA = listOf("Right", "Left", "Forward", "Backward", "Up", "Down")
    val PONTOS = listOf("P1X", "P1Y", "P1Size", "P2X", "P2Y", "P2Size")
    private val GIRA = listOf("Pitch Up", "Pitch Down", "Roll Right", "Roll Left", "Yaw Left", "Yaw Right")
    /**
     * Seis eixos de aceleração e seis de giro para cada mão do controle, mais seis de aceleração para o Nunchuk, e dois para o quanto o controle está girado em volta da
     * linha para onde aponta. Esse giro vai pela inclinação do motor, que o põe na gravidade e nos pontos da mira: o jogo larga a mira quando os dois não batem. O segundo de cada par é o
     * lado negativo do mesmo valor. Os seis últimos pares são os dois pontos da barra de sensores, como a câmera de um Wii Remote os vê: só o celular os dá
     */
    @JvmField val EIXOS: List<String> = (1..4).flatMap { j -> ACELERA.map { "Cam$j Accel $it" } + GIRA.map { "Cam$j Gyro $it" } + ACELERA.map { "Cam$j Nunchuk $it" } + listOf("Cam$j Tilt Right", "Cam$j Tilt Left") + PONTOS.flatMap { listOf("Cam$j $it", "Cam$j $it Menos") } }
    private const val POR_JOGADOR = 32
    /** O celular de cada jogador está ligado: o Wii Remote dele aponta pelos pontos, e não pelo dedo */
    @Volatile private var comCelular = BooleanArray(4)
    fun celular(j: Int) = comCelular[j]

    /** O que vale nesta abertura. null: sem câmera */
    @Volatile var escolha: Camera.Escolha? = null
        private set
    private var cena: Cena? = null
    private var nome = ""
    private var tela: JogoDolphin? = null
    private val m = FloatArray(7)
    /** O dedo na tela aponta: até um pouco depois de sair dela, a mão não inclina o controle */
    @Volatile private var dedo = 0L
    /** O direcional direito do controle de cada um também, para escolher nos menus */
    private val alavanca = LongArray(4)

    /** Antes de o motor ligar, para os controles já nascerem certos */
    fun prepara(a: JogoDolphin, nome: String) {
        val x = if (SoDoJogo.console == Console.WII) Camera.escolha(a, Console.WII, a.chave, nome) else null
        val semCamera = x != null && !x.celular && !Camera.pode(a)
        if (semCamera) a.avisa("O Forja está sem a permissão da câmera. Ligue de novo Jogar com a câmera, na página do jogo")
        escolha = if (!semCamera) x else if (x!!.celulares > 0) x.semCamera() else null
        tela = a; this.nome = nome
    }

    /** O jogo já roda */
    fun comecou(naFrente: Boolean, menu: Boolean) {
        val a = tela ?: return
        val x = escolha ?: return
        if (cena != null) return
        registra()
        Log.i("Forja", "movimento: Wii, ${x.naCamera} na câmera, ${x.celulares} com celular, mãos ${x.direita.map { if (it) "direita" else "esquerda" }}, resposta ${x.resposta}, ${if (x.nunchuk) "com Nunchuk" else "sem Nunchuk"}, controle ${if (x.ajuda) "ajuda" else "outro jogador"}")
        cena = Cena.nova(a, x, nome, BOTOES, this).also { corpo = (it as? CenaDupla)?.camera?.jogadores; braco(it); it.menu(menu); if (naFrente) it.volta() }
    }
    /** Os botões da tela, ao sumirem ou voltarem, levam junto a mira e os botões do primeiro jogador da câmera */
    fun registra() { braco(cena); cena?.refaz(); alavanca.fill(0); for (j in 0 until (escolha?.pessoas ?: 0)) InputOverrider.registerWii(j) }
    private fun braco(c: Cena?) { (c as? CenaMovimento ?: (c as? CenaDupla)?.camera)?.semBraco = Controles.nunchuk() == true || (0 until (escolha?.naCamera ?: 0)).all { comCelular[it] } }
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
        else if (alavanca[j] == Long.MAX_VALUE) { alavanca[j] = SystemClock.elapsedRealtime(); Log.i("Forja", "movimento: a mira do jogador ${j + 1} volta ao meio") }
    }
    /** O motor refez os controles, e o direcional vale zero até mexer de novo: a mão volta a inclinar o controle */
    fun refeitos() { alavanca.fill(0) }

    /** Uma vez, no registro: o que saiu daqui e o que o motor lê nos mesmos eixos */
    private fun confere() = runCatching {
        val l = ControllerInterface.getDevice(APARELHO)?.getInputs()?.filter { it.getName().startsWith("Cam1") || it.getName().startsWith("Cam2 Accel") }?.take(20)
        Log.i("Forja", "movimento: mando ${m.joinToString { "%.2f".format(it) }}, o motor lê ${l?.joinToString { "%.2f".format(it.getState()) }}")
    }
    private var primeira = 0L

    override fun desenho() = if (Controles.nunchuk() == true) Recado.WII_NUNCHUK else Recado.WII
    override fun ligados(l: BooleanArray) {
        val novo = BooleanArray(4) { it < l.size && l[it] }
        if (novo.contentEquals(comCelular)) return
        comCelular = novo
        tela?.celularMudou()
    }
    private val pontos = FloatArray(6)
    private val parado = FloatArray(6).also { it[2] = 9.80665f }
    private val alavancaDoToque = BooleanArray(4)
    /** O que já está em cada eixo: com quatro celulares, mandar só o que mudou poupa dezenas de milhares de chamadas por segundo. De meio em meio segundo vai tudo de novo */
    private val noEixo = FloatArray(EIXOS.size) { Float.NaN }
    private var tudoDeNovo = 0L

    override fun celular(jogador: Int, antes: Int, agora: Int, x: Float, y: Float) {
        for ((bit, c) in DO_CELULAR) if ((antes xor agora) and bit != 0) aperta(4, jogador, c, agora and bit != 0)
        val mexe = x != 0f || y != 0f
        if (mexe) { InputOverrider.setControlState(jogador, ControlId.NUNCHUK_STICK_X, x.toDouble()); InputOverrider.setControlState(jogador, ControlId.NUNCHUK_STICK_Y, y.toDouble()) }
        else if (alavancaDoToque[jogador]) { InputOverrider.clearControlState(jogador, ControlId.NUNCHUK_STICK_X); InputOverrider.clearControlState(jogador, ControlId.NUNCHUK_STICK_Y) }
        alavancaDoToque[jogador] = mexe
    }
    /** Com a câmera e os celulares juntos: quem está nela. Aí só a linha do celular fala com o motor */
    @Volatile private var corpo: Jogadores? = null
    private var juntos: Juntos? = null
    private var e = 0
    private fun par(v: Float) { repeat(2) { if (noEixo[e] != v) { noEixo[e] = v; ControllerInterface.poeEixo(APARELHO, EIXOS[e], v) }; e++ } }

    /** O celular na mão: os sensores dele como são, e os pontos da barra. Sem ele, o Wii Remote fica deitado e parado */
    private fun mandaCelular(j: Celulares, i: Int, nanos: Long) {
        val tem = i < j.quantos() && j.ligado(i); val c = corpo?.takeIf { i < it.quantos() }
        if (!tem && c != null) { mandaCorpo(c, i, nanos); return }
        if (!tem) { parado.copyInto(m); pontos.fill(0f) }
        else if (c == null) { j.sensores(i, nanos, m); j.barra(i, nanos, pontos) }
        else (juntos ?: Juntos(c, j).also { juntos = it }).mede(i, nanos, m, pontos)
        for (k in 0..5) par(m[k])
        (c ?: j).outraMao(i, nanos, m)
        for (k in 0..2) par(m[k])
        par(0f)
        for (v in pontos) par(v)
    }
    /** Só o corpo: a mão faz o movimento, e o ponteiro é do dedo ou do direcional direito */
    private fun mandaCorpo(j: Jogadores, i: Int, nanos: Long) {
        j.sensoresSemRolar(i, nanos, m)
        for (k in 0..5) par(m[k])
        // com a mira no dedo ou no direcional, a mão pode estar de qualquer jeito: o jogo recebe o controle com os botões para cima, e não perde a mira
        val agora = SystemClock.elapsedRealtime(); val rola = m[6]
        val dela = !(i == 0 && agora - dedo < DEDO_MS) && agora - alavanca[i] >= 1500
        if (Controles.nunchuk() == true) { j.outraMao(i, nanos, m); for (k in 0..2) par(m[k]) } else e += 6
        par(if (dela) (rola / Math.PI).toFloat() else 0f)
    }

    override fun manda(j: Fonte, nanos: Long) {
        if (j is Jogadores && corpo != null) return
        if (nanos - tudoDeNovo > 500_000_000L) { tudoDeNovo = nanos; noEixo.fill(Float.NaN) }
        if (primeira == 0L) primeira = nanos else if (primeira > 0 && nanos - primeira > 20_000_000_000L) { primeira = -1; confere() }
        for (i in 0 until if (j is Celulares) escolha?.pessoas ?: 0 else j.quantos()) {
            e = i * POR_JOGADOR
            if (j is Jogadores) mandaCorpo(j, i, nanos) else mandaCelular(j as Celulares, i, nanos)
        }
    }

    /** O cartão, o braço livre e o celular apertam os mesmos botões: um só é solto quando ninguém mais o segura. Chamado de várias linhas */
    private val segura = HashMap<Int, Int>()
    private fun aperta(quem: Int, jogador: Int, codigo: Int, sim: Boolean) = synchronized(segura) {
        val k = jogador shl 16 or codigo; val a = segura[k] ?: 0; val n = if (sim) a or quem else a and quem.inv()
        segura[k] = n
        // solto, o botão volta a ser do controle de verdade, se houver um
        if (n != 0) InputOverrider.setControlState(jogador, codigo, 1.0) else InputOverrider.clearControlState(jogador, codigo)
    }
    override fun botao(jogador: Int, codigo: Int, aperta: Boolean) = aperta(1, jogador, codigo, aperta)
    /** Quem tem um celular aperta nele: o braço, que pode estar apontando, não */
    override fun gesto(jogador: Int, b: Boolean, aperta: Boolean) = aperta(2, jogador, if (b) ControlId.WIIMOTE_B_BUTTON else ControlId.WIIMOTE_A_BUTTON, aperta && !comCelular[jogador])

    /** Enquanto os botões da tela estão à vista, a mira é do dedo */
    private const val DEDO_MS = org.dolphinemu.dolphinemu.overlay.InputOverlay.TOQUE_MS
    private val DO_CELULAR = listOf(Recado.A to ControlId.WIIMOTE_A_BUTTON, Recado.B to ControlId.WIIMOTE_B_BUTTON, Recado.UM to ControlId.WIIMOTE_ONE_BUTTON, Recado.DOIS to ControlId.WIIMOTE_TWO_BUTTON,
        Recado.MENOS to ControlId.WIIMOTE_MINUS_BUTTON, Recado.MAIS to ControlId.WIIMOTE_PLUS_BUTTON, Recado.CASA to ControlId.WIIMOTE_HOME_BUTTON,
        Recado.CIMA to ControlId.WIIMOTE_DPAD_UP, Recado.BAIXO to ControlId.WIIMOTE_DPAD_DOWN, Recado.ESQUERDA to ControlId.WIIMOTE_DPAD_LEFT, Recado.DIREITA to ControlId.WIIMOTE_DPAD_RIGHT,
        Recado.C to ControlId.NUNCHUK_C_BUTTON, Recado.Z to ControlId.NUNCHUK_Z_BUTTON)
    private val BOTOES = listOf(Botao("◀", "Esquerda", ControlId.WIIMOTE_DPAD_LEFT), Botao("▲", "Cima", ControlId.WIIMOTE_DPAD_UP), Botao("▼", "Baixo", ControlId.WIIMOTE_DPAD_DOWN), Botao("▶", "Direita", ControlId.WIIMOTE_DPAD_RIGHT),
        Botao("A", "A", ControlId.WIIMOTE_A_BUTTON), Botao("B", "B", ControlId.WIIMOTE_B_BUTTON), Botao("1", "Um", ControlId.WIIMOTE_ONE_BUTTON), Botao("2", "Dois", ControlId.WIIMOTE_TWO_BUTTON),
        Botao("−", "Menos", ControlId.WIIMOTE_MINUS_BUTTON), Botao("+", "Mais", ControlId.WIIMOTE_PLUS_BUTTON))
}
