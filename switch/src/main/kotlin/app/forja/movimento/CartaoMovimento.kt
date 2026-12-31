// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.movimento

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
import app.forja.core.movimento.Jogadores

/** O cartão da câmera por cima do jogo: o que ela vê, para a pessoa se colocar no lugar, e os botões do controle de cada uma. Um toque o encolhe até sobrar uma linha */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class CartaoMovimento(c: Context, private val j: Jogadores, gestos: Boolean, botoes: List<Botao>, private val aperta: (Int, Int, Boolean) -> Unit, private val troca: () -> Unit, private val deNovo: () -> Unit) : LinearLayout(c) {
    var gestos = gestos
        set(v) { field = v; aceso(-1, false, false) }
    /** sinal: o que aparece no botão; nome: o que o leitor de tela diz; codigo: o do console */
    class Botao(val sinal: String, val nome: String, val codigo: Int)
    private val estado = texto(15f, 0xFFEAF4FF.toInt())
    private val dica = texto(13f, 0xFFA9C4DE.toInt())
    private val espelho = Espelho(c)
    /** Com o cartão fechado também: o que o braço livre aperta, aceso enquanto aperta */
    private val sinais = LinearLayout(c).apply { orientation = HORIZONTAL }
    private val sinalA = sinal(); private val sinalB = sinal()
    private val dentro = LinearLayout(c).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val bola = GradientDrawable().apply { shape = GradientDrawable.OVAL; setSize(dp(10), dp(10)) }
    private var parou = false
    private var aberto = true
    private var mexeu = false
    private var viuDesde = 0L
    private var ultima = 0L
    private var atual = -1
    /** De quem são os botões do cartão */
    private var dono = 0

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
        for (s in listOf(sinalA, sinalB)) sinais.addView(s, cabe().apply { setMargins(dp(3), 0, dp(3), dp(2)) })
        addView(sinais, cabe())
        aceso(-1, false, false)
        dentro.addView(espelho, LayoutParams(dp(148), dp(111)))
        val lado = LinearLayout(c).apply { orientation = VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(10), 0, 0, 0) }
        lado.addView(dica, cabe())
        for (l in botoes.chunked(4)) lado.addView(LinearLayout(c).apply { for (b in l) addView(botao(b), LayoutParams(dp(48), dp(40)).apply { setMargins(dp(3), dp(5), dp(3), 0) }) }, cabe())
        if (j.quantos() > 1) lado.addView(LinearLayout(c).apply {
            val de = largo("Botões do 1", "De quem são os botões do cartão")
            de.setOnClickListener { mexeu = true; dono = 1 - dono; de.text = "Botões do ${dono + 1}"; de.setTextColor(CORES[dono]) }
            de.setTextColor(CORES[0])
            addView(de, LayoutParams(dp(102), dp(40)).apply { setMargins(dp(3), dp(5), dp(3), 0) })
            addView(largo("Trocar 1 e 2", "Trocar o jogador 1 com o 2").apply { setOnClickListener { mexeu = true; troca() } }, LayoutParams(dp(102), dp(40)).apply { setMargins(dp(3), dp(5), dp(3), 0) })
        }, cabe())
        dentro.addView(lado, cabe())
        addView(dentro, cabe())
        diz(ABRINDO)
    }

    private fun dp(v: Int) = Math.round(v * resources.displayMetrics.density)
    private fun cabe() = LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    private fun texto(t: Float, cor: Int) = TextView(context).apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, t); setTextColor(cor); gravity = Gravity.CENTER; maxWidth = dp(220) }

    private fun sinal() = TextView(context).apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); setPadding(dp(10), dp(4), dp(10), dp(4)) }
    /** Os botões que o braço livre de um jogador aperta agora. jogador -1: só arruma os nomes */
    fun aceso(jogador: Int, a: Boolean, b: Boolean) = post {
        sinais.visibility = if (gestos) VISIBLE else GONE
        val braco = if ((0 until j.quantos()).any { j.direita(it) != j.direita(0) }) "outro braço" else if (j.direita(0)) "braço esquerdo" else "braço direito"
        sinalA.text = "A: $braco para cima"; sinalB.text = "B: $braco para o lado"
        for ((s, sim) in listOf(sinalA to a, sinalB to b)) {
            s.setTextColor(if (sim) 0xFF07121F.toInt() else 0xFFA9C4DE.toInt())
            s.background = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(if (sim) CORES[maxOf(jogador, 0)] else 0xFF16293F.toInt()) }
        }
    }

    private fun largo(s: String, nome: String) = TextView(context).apply {
        text = s; contentDescription = nome; gravity = Gravity.CENTER; setTextColor(0xFFEAF4FF.toInt()); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); isFocusable = false
        background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(0xFF1C3552.toInt()) }
    }

    private fun botao(b: Botao) = TextView(context).apply {
        text = b.sinal; contentDescription = "Controle da câmera, ${b.nome}"; gravity = Gravity.CENTER; setTextColor(0xFFEAF4FF.toInt()); setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(0xFF1C3552.toInt()) }
        var de = 0
        setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { mexeu = true; v.alpha = 0.6f; de = dono; aperta(de, b.codigo, true) }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { v.alpha = 1f; aperta(de, b.codigo, false) }
            }
            true
        }
    }

    private fun abre(sim: Boolean) { aberto = sim; dentro.visibility = if (sim) VISIBLE else GONE }

    /** e: ABRINDO, ou quem está na imagem: 1 e 2 são a mão do controle de cada jogador à vista, 4 e 8 o corpo */
    fun diz(e: Int) = post {
        parou = false
        if (e == atual) return@post
        atual = e
        val dois = j.quantos() > 1
        val falta = if (e and 1 == 0) 0 else 1   // o primeiro sem a mão à vista
        val certo = e != ABRINDO && e and 3 == if (dois) 3 else 1
        estado.text = when {
            e == ABRINDO -> "Abrindo a câmera"
            certo -> if (dois) "Vejo vocês dois" else "Vejo você"
            e and (4 shl falta) != 0 -> (if (dois) "Jogador ${falta + 1}: mostre" else "Mostre") + if (j.direita(falta)) " a mão direita" else " a mão esquerda"
            !dois -> "Não vejo você"
            e and 12 == 0 -> "Não vejo vocês"
            else -> "Não vejo o jogador ${falta + 1}"
        }
        bola.setColor(when { certo -> 0xFF39D98A.toInt(); e == ABRINDO -> 0xFF7CC4FF.toInt(); else -> 0xFFFFB020.toInt() })
        dica.text = when {
            !certo -> if (dois) "Fiquem lado a lado, a uns 2 metros, com o corpo todo na imagem" else "Fique a uns 2 metros, com o corpo todo na imagem"
            gestos -> "O outro braço aperta: até a altura do rosto é o A, aberto para o lado é o B"
            else -> "Feche a mão, como se segurasse o controle"
        }
    }

    fun falhou(s: String) = post {
        parou = true; atual = -1
        estado.text = "A câmera $s. Toque para tentar de novo"
        bola.setColor(0xFFFF6B6B.toInt())
    }

    /** Uma leitura, na linha da câmera. A imagem do cartão muda poucas vezes por segundo, e só com ele aberto */
    fun le(c: Array<AchaCorpo.Corpo>, achou: BooleanArray, im: AchaCorpo.Imagem, o: Olho?) {
        val t = SystemClock.elapsedRealtime()
        var e = 0
        for (i in achou.indices) { if (j.mao(i)) e = e or (1 shl i); if (achou[i]) e = e or (4 shl i) }
        diz(e)
        val certo = e and 3 == if (achou.size > 1) 3 else 1
        if (!certo) viuDesde = 0 else if (viuDesde == 0L) viuDesde = t
        if (viuDesde != 0L && t - viuDesde > 6000 && aberto && !mexeu) post { if (!mexeu) abre(false) }   // já se colocou: o jogo volta a ter a tela toda
        if (!aberto || t - ultima < 200) return
        ultima = t
        espelho.mostra(c, achou, im, if (o == null || o.leituras <= 0) "" else "%.0f/s, %.0f ms (%s), atraso %.0f ms".format(o.leituras, o.ms, when (o.lugar) { Lugar.PROCESSADOR -> "CPU"; Lugar.PLACA -> "GPU"; Lugar.CHIP -> "IA" }, o.atraso))
    }

    /** A imagem da câmera, pequena, em cinza e espelhada, com os braços e o tronco por cima */
    private class Espelho(c: Context) : View(c) {
        private val lapis = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private var bmp: Bitmap? = null
        private var ossos: Array<FloatArray?> = arrayOfNulls(2)
        private var medida = ""
        private var numeros = false

        fun mostra(c: Array<AchaCorpo.Corpo>, achou: BooleanArray, im: AchaCorpo.Imagem, m: String) {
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
            val r = Array(2) { q -> if (q >= c.size || !achou[q]) null else FloatArray(OSSOS.size * 2) { i -> OSSOS[i / 2].let { k -> if (i % 2 == 0) 1 - c[q].x[k] / c[q].largura else c[q].y[k] / c[q].altura } } }
            val muitos = c.size > 1
            post { bmp = b; ossos = r; numeros = muitos; medida = m; invalidate() }
        }

        override fun onDraw(k: Canvas) {
            val b = bmp
            if (b == null) { lapis.color = 0xFF0A1220.toInt(); k.drawRect(0f, 0f, width.toFloat(), height.toFloat(), lapis); return }
            val e = minOf(width.toFloat() / b.width, height.toFloat() / b.height)
            val r = RectF((width - b.width * e) / 2, (height - b.height * e) / 2, (width + b.width * e) / 2, (height + b.height * e) / 2)
            lapis.color = 0xFFFFFFFF.toInt()
            k.drawBitmap(b, null, r, lapis)
            lapis.strokeWidth = resources.displayMetrics.density * 3
            lapis.strokeCap = Paint.Cap.ROUND
            for ((q, o) in ossos.withIndex()) {
                if (o == null) continue
                lapis.color = CORES[q]
                for (i in 0 until o.size / 4) k.drawLine(r.left + o[i * 4] * r.width(), r.top + o[i * 4 + 1] * r.height(), r.left + o[i * 4 + 2] * r.width(), r.top + o[i * 4 + 3] * r.height(), lapis)
                if (!numeros) continue
                lapis.textSize = resources.displayMetrics.scaledDensity * 18
                k.drawText("${q + 1}", r.left + (o[0] + o[2]) / 2 * r.width() - lapis.textSize / 4, r.top + maxOf((o[1] + o[3]) / 2 - 0.12f, 0.16f) * r.height(), lapis)   // em cima dos ombros
            }
            lapis.color = 0xFFEAF4FF.toInt()
            lapis.textSize = resources.displayMetrics.scaledDensity * 9
            k.drawText(medida, r.left + 8, r.bottom - 8, lapis)
        }
    }

    companion object {
        const val ABRINDO = -2
        /** O jogador 1 e o 2 */
        private val CORES = intArrayOf(0xFF4DB2FF.toInt(), 0xFFFFA53D.toInt())
        /** Pares de pontos do corpo: ombros, braços e tronco */
        private val OSSOS = intArrayOf(11, 12, 11, 13, 13, 15, 12, 14, 14, 16, 11, 23, 12, 24, 23, 24)
    }
}
