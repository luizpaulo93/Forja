// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.wiiu

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import app.forja.core.movimento.AchaCorpo
import dev.dfd.fractal.nativeinterface.NativeInput.WiimoteButton

/** O cartão da câmera por cima do jogo: o que ela vê, para a pessoa se colocar no lugar, e os botões do Wii Remote. Um toque o encolhe até sobrar uma linha */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class CartaoMovimento(c: Context, private val direita: Boolean, private val aperta: (Int, Boolean) -> Unit, private val deNovo: () -> Unit) : LinearLayout(c) {
    private val estado = texto(15f, 0xFFEAF4FF.toInt())
    private val dica = texto(13f, 0xFFA9C4DE.toInt())
    private val espelho = Espelho(c)
    private val dentro = LinearLayout(c).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val bola = GradientDrawable().apply { shape = GradientDrawable.OVAL; setSize(dp(10), dp(10)) }
    private var parou = false
    private var aberto = true
    private var mexeu = false
    private var viuDesde = 0L
    private var ultima = 0L
    private var atual = -1

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(14), dp(4), dp(14), dp(6))
        background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(0xD8101B2D.toInt()); setStroke(dp(1), 0xFF24405F.toInt()) }
        translationY = dp(8).toFloat()
        estado.setCompoundDrawablesRelativeWithIntrinsicBounds(bola, null, null, null)
        estado.compoundDrawablePadding = dp(8)
        estado.minHeight = dp(40)
        estado.isFocusable = false   // o controle de verdade é do jogo
        estado.setOnClickListener { mexeu = true; if (parou) deNovo() else abre(!aberto) }
        addView(estado, cabe())
        dentro.addView(espelho, LayoutParams(dp(148), dp(111)))
        val lado = LinearLayout(c).apply { orientation = VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(10), 0, 0, 0) }
        lado.addView(dica, cabe())
        val botoes = listOf("◀" to WiimoteButton.LEFT, "▲" to WiimoteButton.UP, "▼" to WiimoteButton.DOWN, "▶" to WiimoteButton.RIGHT, "A" to WiimoteButton.A, "B" to WiimoteButton.B, "−" to WiimoteButton.MINUS, "+" to WiimoteButton.PLUS)
        val nomes = listOf("Esquerda", "Cima", "Baixo", "Direita", "A", "B", "Menos", "Mais")
        for (l in 0..1) lado.addView(LinearLayout(c).apply { for (i in l * 4 until l * 4 + 4) addView(botao(botoes[i].first, nomes[i], botoes[i].second), LayoutParams(dp(48), dp(40)).apply { setMargins(dp(3), dp(5), dp(3), 0) }) }, cabe())
        dentro.addView(lado, cabe())
        addView(dentro, cabe())
        diz(ABRINDO)
    }

    private fun dp(v: Int) = Math.round(v * resources.displayMetrics.density)
    private fun cabe() = LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    private fun texto(t: Float, cor: Int) = TextView(context).apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, t); setTextColor(cor); gravity = Gravity.CENTER; maxWidth = dp(220) }

    private fun botao(s: String, nome: String, b: Int) = TextView(context).apply {
        text = s; contentDescription = "Controle da câmera, $nome"; gravity = Gravity.CENTER; setTextColor(0xFFEAF4FF.toInt()); setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(0xFF1C3552.toInt()) }
        setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { mexeu = true; v.alpha = 0.6f; aperta(b, true) }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { v.alpha = 1f; aperta(b, false) }
            }
            true
        }
    }

    private fun abre(sim: Boolean) { aberto = sim; dentro.visibility = if (sim) VISIBLE else GONE }

    fun diz(e: Int) = post {
        parou = false
        if (e == atual) return@post
        atual = e
        estado.text = when (e) { VEJO -> "Vejo você"; SEM_MAO -> if (direita) "Mostre a mão direita" else "Mostre a mão esquerda"; NINGUEM -> "Não vejo você"; else -> "Abrindo a câmera" }
        bola.setColor(when (e) { VEJO -> 0xFF39D98A.toInt(); ABRINDO -> 0xFF7CC4FF.toInt(); else -> 0xFFFFB020.toInt() })
        dica.text = if (e == VEJO) "Feche a mão, como se segurasse o controle" else "Fique a uns 2 metros, com o corpo todo na imagem"
    }

    fun falhou(s: String) = post {
        parou = true; atual = -1
        estado.text = "A câmera $s. Toque para tentar de novo"
        bola.setColor(0xFFFF6B6B.toInt())
    }

    /** Uma leitura, na linha da câmera. A imagem do cartão muda poucas vezes por segundo, e só com ele aberto */
    fun le(c: AchaCorpo.Corpo?, ve: Boolean, im: AchaCorpo.Imagem, o: Olho?) {
        val t = SystemClock.elapsedRealtime()
        diz(if (ve) VEJO else if (c != null) SEM_MAO else NINGUEM)
        if (!ve) viuDesde = 0 else if (viuDesde == 0L) viuDesde = t
        if (viuDesde != 0L && t - viuDesde > 6000 && aberto && !mexeu) post { if (!mexeu) abre(false) }   // já se colocou: o jogo volta a ter a tela toda
        if (!aberto || t - ultima < 200) return
        ultima = t
        espelho.mostra(c, im, if (o == null || o.leituras <= 0) "" else "%.0f por segundo, %.0f ms".format(o.leituras, o.ms))
    }

    /** A imagem da câmera, pequena, em cinza e espelhada, com os braços e o tronco por cima */
    private class Espelho(c: Context) : View(c) {
        private val lapis = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private var bmp: Bitmap? = null
        private var ossos = FloatArray(0)
        private var medida = ""

        fun mostra(c: AchaCorpo.Corpo?, im: AchaCorpo.Imagem, m: String) {
            val passo = 4
            val l = im.larguraEmPe() / passo
            val a = im.alturaEmPe() / passo
            val p = IntArray(l * a)
            for (y in 0 until a) for (x in 0 until l) {
                val px = (l - 1 - x) * passo
                val py = y * passo
                val s = when (im.giro) {
                    90 -> (im.altura - 1 - px) * im.linhaY + py
                    180 -> (im.altura - 1 - py) * im.linhaY + im.largura - 1 - px
                    270 -> px * im.linhaY + im.largura - 1 - py
                    else -> py * im.linhaY + px
                }
                val v = im.y[s].toInt() and 255
                p[y * l + x] = 0xFF000000.toInt() or (v * 0x010101)
            }
            val b = Bitmap.createBitmap(p, l, a, Bitmap.Config.ARGB_8888)
            val r = if (c == null) FloatArray(0) else FloatArray(OSSOS.size * 2) { i -> OSSOS[i / 2].let { k -> if (i % 2 == 0) 1 - c.x[k] / c.largura else c.y[k] / c.altura } }
            post { bmp = b; ossos = r; medida = m; invalidate() }
        }

        override fun onDraw(k: Canvas) {
            val b = bmp
            if (b == null) { lapis.color = 0xFF0A1220.toInt(); k.drawRect(0f, 0f, width.toFloat(), height.toFloat(), lapis); return }
            val e = minOf(width.toFloat() / b.width, height.toFloat() / b.height)
            val r = RectF((width - b.width * e) / 2, (height - b.height * e) / 2, (width + b.width * e) / 2, (height + b.height * e) / 2)
            lapis.color = 0xFFFFFFFF.toInt()
            k.drawBitmap(b, null, r, lapis)
            lapis.color = 0xFF2E9BFF.toInt()
            lapis.strokeWidth = resources.displayMetrics.density * 3
            lapis.strokeCap = Paint.Cap.ROUND
            for (i in 0 until ossos.size / 4) k.drawLine(r.left + ossos[i * 4] * r.width(), r.top + ossos[i * 4 + 1] * r.height(), r.left + ossos[i * 4 + 2] * r.width(), r.top + ossos[i * 4 + 3] * r.height(), lapis)
            lapis.color = 0xFFEAF4FF.toInt()
            lapis.textSize = resources.displayMetrics.scaledDensity * 11
            k.drawText(medida, r.left + 8, r.bottom - 8, lapis)
        }
    }

    companion object {
        const val ABRINDO = 0
        const val VEJO = 1
        const val SEM_MAO = 2
        const val NINGUEM = 3
        /** Pares de pontos do corpo: ombros, braços e tronco */
        private val OSSOS = intArrayOf(11, 12, 11, 13, 13, 15, 12, 14, 14, 16, 11, 23, 12, 24, 23, 24)
    }
}
