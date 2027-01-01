// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.ps2

import android.app.Activity
import android.content.Context
import android.util.Log
import android.view.KeyEvent
import app.forja.core.Pastas
import app.forja.core.celular.Celulares
import app.forja.core.celular.Recado
import app.forja.movimento.CenaCelular
import app.forja.movimento.Console
import app.forja.tela.ComCelular
import com.armsx2.input.PadRouter
import com.armsx2.ui.touch.TouchControls
import kr.co.iefriends.pcsx2.NativeApp
import kotlin.math.abs
import kotlin.math.roundToInt

/** O celular como um DualShock 2 inteiro, deitado: o primeiro na entrada 1, o segundo na 2, e do terceiro em diante pelo adaptador de quatro, como os controles de verdade */
object CelularPs2 : Ponte.Celular, Console {
    private val PS2 = Pastas.Console.PS2
    private var cena: CenaCelular? = null
    private var e: ComCelular.Escolha? = null
    private var tela: Activity? = null
    private var aberto = false
    private var naFrente = true
    private val alavancas = Array(4) { FloatArray(4) }

    override fun quantos(c: Context, serial: String, nome: String) = ComCelular.escolha(c, PS2, serial, nome)?.pessoas ?: 0
    override fun outroJogador(c: Context, serial: String, nome: String) = ComCelular.escolha(c, PS2, serial, nome)?.ajuda == false
    override fun resumo(c: Context, serial: String, nome: String): String = ComCelular.resumo(c, PS2, serial, nome)
    override fun titulo(): String = ComCelular.TITULO
    override fun noMenu(a: Activity, serial: String, nome: String) = ComCelular.noMenu(a, PS2, serial, nome) { liga(a, serial, nome) }

    override fun comecou(a: Activity, serial: String, nome: String) { if (tela !== a || cena == null) liga(a, serial, nome) }

    private fun liga(a: Activity, serial: String, nome: String) {
        cena?.fecha(); cena = null
        tela = a
        val x = ComCelular.escolha(a, PS2, serial, nome)
        e = x
        PadRouter.celulares(if (x != null && !x.ajuda) x.pessoas else 0)
        ligados(BooleanArray(4))
        if (x == null) return
        entradas(x)
        Log.i("Forja", "celular: ps2, ${x.pessoas} com celular, controle ${if (x.ajuda) "ajuda" else "outro jogador"}")
        cena = CenaCelular(a, x, nome, this).also { it.menu(aberto); if (naFrente) it.volta() }
    }

    /** O jogo já pode estar aberto: as entradas que faltam são ligadas agora. Param o jogo por um instante, por isso fora da linha da tela */
    private fun entradas(x: ComCelular.Escolha) {
        val jogam = Ponte.jogadores(0).coerceAtLeast(x.pessoas) + if (x.ajuda) 0 else app.forja.core.controle.Controles.quantos()
        if (jogam < 2) return
        val adaptador = jogam > 2 && !PadRouter.multitapEnabled && !PadRouter.adaptador
        if (adaptador) PadRouter.usaAdaptador(true)
        Thread({ runCatching { NativeApp.enablePad2(); if (adaptador) NativeApp.setMultitap(0, true) }.onFailure { Log.w("Forja", "celular: entradas do ps2", it) } }, "forja-entradas").start()
    }

    override fun menu(aberto: Boolean) { this.aberto = aberto; cena?.menu(aberto) }
    override fun volta() { naFrente = true; cena?.volta() }
    override fun para() { naFrente = false; cena?.para() }

    // ---- O console ----

    override fun manda(j: Celulares, nanos: Long) {}
    override val naHora get() = true
    override fun desenho() = Recado.PS2
    override fun ligados(l: BooleanArray) {
        PadRouter.comCelular = l.any { it }
        tela?.runOnUiThread { TouchControls.refreshGamepadConnected() }
    }
    override fun celular(jogador: Int, antes: Int, agora: Int, x: Float, y: Float, x2: Float, y2: Float) {
        val t = PadRouter.tomadaDoCelular(jogador)
        for ((bit, k) in BOTOES) if ((antes xor agora) and bit != 0) {
            val sim = agora and bit != 0
            PadRouter.envia(t, k, if (sim && (k == KeyEvent.KEYCODE_BUTTON_L2 || k == KeyEvent.KEYCODE_BUTTON_R2)) CHEIO else 0, sim)
        }
        val v = alavancas[jogador]
        for ((i, q) in floatArrayOf(x, y, x2, y2).withIndex()) {
            if (q == v[i]) continue
            v[i] = q
            // os códigos do núcleo para cada direcional: cima, direita, baixo, esquerda
            val base = if (i < 2) 110 else 120
            val mais = base + if (i % 2 == 0) 1 else 0
            val menos = base + if (i % 2 == 0) 3 else 2
            val f = (abs(q) * CHEIO).roundToInt().coerceIn(0, CHEIO)
            PadRouter.envia(t, mais, if (q > 0) f else 0, q > 0 && f > 0)
            PadRouter.envia(t, menos, if (q < 0) f else 0, q < 0 && f > 0)
        }
    }

    private const val CHEIO = 32767
    private val BOTOES = listOf(Recado.A to KeyEvent.KEYCODE_BUTTON_A, Recado.B to KeyEvent.KEYCODE_BUTTON_B, Recado.UM to KeyEvent.KEYCODE_BUTTON_Y, Recado.DOIS to KeyEvent.KEYCODE_BUTTON_X,
        Recado.C to KeyEvent.KEYCODE_BUTTON_L1, Recado.Z to KeyEvent.KEYCODE_BUTTON_R1, Recado.ZL to KeyEvent.KEYCODE_BUTTON_L2, Recado.ZR to KeyEvent.KEYCODE_BUTTON_R2,
        Recado.CLIQUE to KeyEvent.KEYCODE_BUTTON_THUMBL, Recado.CLIQUE2 to KeyEvent.KEYCODE_BUTTON_THUMBR, Recado.MENOS to KeyEvent.KEYCODE_BUTTON_SELECT, Recado.MAIS to KeyEvent.KEYCODE_BUTTON_START,
        Recado.CIMA to KeyEvent.KEYCODE_DPAD_UP, Recado.BAIXO to KeyEvent.KEYCODE_DPAD_DOWN, Recado.ESQUERDA to KeyEvent.KEYCODE_DPAD_LEFT, Recado.DIREITA to KeyEvent.KEYCODE_DPAD_RIGHT)
}
