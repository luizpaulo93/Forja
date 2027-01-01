// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.wiiu

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import app.forja.core.Contrato
import app.forja.core.Fim
import app.forja.tela.AbertoMais
import app.forja.tela.Abertura
import app.forja.tela.WiiU
import dev.dfd.fractal.emulation.EmulationActivity
import dev.dfd.fractal.nativeinterface.NativeEmulation
import dev.dfd.fractal.nativeinterface.NativeSettings
import java.io.File

/** O jogo de Wii U: a tela do Fractal, com o jeito do Forja de entrar, sair e voltar de onde parou */
class JogoWiiU : EmulationActivity() {
    lateinit var chave: String
        private set
    lateinit var pasta: File
        private set
    var recomeca = false
        private set
    @Volatile var saindo = false
        private set
    @Volatile var naFrente = false
        private set
    private var guardando: Thread? = null
    private var cortina: View? = null

    override val podeAbrir get() = Iniciador.erro == null && intent.getStringExtra(Contrato.JOGO) != null

    override fun getGamePath(): String = intent.getStringExtra(Contrato.JOGO)!!

    override fun onCreate(savedInstanceState: Bundle?) {
        chave = intent.getStringExtra(Contrato.SERIAL) ?: ""
        pasta = File(intent.getStringExtra(Contrato.PASTA) ?: "")
        recomeca = intent.getBooleanExtra(Contrato.RECOMECA, false)
        Ponto.tela = this
        Iniciador.erro?.let { avisa("O motor do Wii U não abriu neste aparelho: $it") }
        if (podeAbrir) AbertoMais.abriu(this, "wiiu", chave)
        app.forja.core.controle.Controles.comeca(this, 8)
        super.onCreate(savedInstanceState)
        if (!podeAbrir) return
        window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }
        intent.getStringExtra(AVISO)?.let(::avisa)
        window.decorView.postDelayed(relogio, 1000)
        abertura = Abertura(this, intent.getStringExtra(Contrato.CAPA), intent.getStringExtra(Contrato.NOME), "Abrindo o jogo").also {
            addContentView(it, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            olha(0)
        }
    }

    private var abertura: Abertura? = null

    /** A tela de abertura sai na primeira imagem do jogo, ou vinte segundos depois de o motor ligar */
    private fun olha(ligado: Int) {
        window.decorView.postDelayed({
            if (isDestroyed || abertura == null) return@postDelayed
            if (ligado > 100 || Ponto.rodando && runCatching { NativeEmulation.getFps() > 0.5 }.getOrDefault(false)) tiraAbertura() else olha(if (Ponto.rodando) ligado + 1 else 0)
        }, 200)
    }

    /** Também quando o motor tem algo a dizer: um erro não pode ficar escondido atrás dela */
    fun tiraAbertura() { abertura?.some(); abertura = null }

    /** De segundo em segundo: o tempo jogado, os ajustes mudados no menu e o ponto de tempo em tempo */
    private val relogio = object : Runnable {
        override fun run() {
            if (isDestroyed || saindo) return
            window.decorView.postDelayed(this, 1000)
            if (!naFrente || !Ponto.rodando || Ponto.noMenu) return
            val s = ++Ponto.segundos
            if (s % 30 == 0) Thread { anotaTempo(30_000); colhe() }.start()
            val m = WiiU.valor(this@JogoWiiU, chave, WiiU.TEMPO).toIntOrNull() ?: 0
            if (m > 0 && s % (m * 60) == 0) Thread { Ponto.guarda() }.start()
        }
    }

    private fun colhe() = runCatching { Preparo.colhe(applicationContext, chave, Preparo.id(chave)) }.onFailure { Log.w("Forja", "wiiu: ajustes", it) }

    private fun anotaTempo(ms: Long) = runCatching {
        val f = File(filesDir, "mais-tempo/wiiu-$chave")
        f.parentFile?.mkdirs()
        f.writeText(((runCatching { f.readText().trim().toLong() }.getOrNull() ?: 0L) + ms).toString())
    }

    override fun onResume() {
        super.onResume()
        naFrente = true
        Movimento.volta()
    }

    /** O Android pode encerrar o app daqui em diante, então o ponto é guardado já */
    override fun onPause() {
        super.onPause()
        naFrente = false
        Movimento.para()
        if (saindo || !Ponto.rodando) return
        guardando = Thread { Ponto.guarda(); colhe(); runCatching { NativeSettings.saveSettings() } }.apply { Ponto.guardando = this; start() }
    }

    override fun onStop() {
        super.onStop()
        runCatching { guardando?.join(9000) }
    }

    override fun onNewIntent(intent: Intent) {
        val outro = intent.getStringExtra(Contrato.SERIAL) != chave || intent.getBooleanExtra(Contrato.RECOMECA, false)
        val antes = getIntent()
        super.onNewIntent(intent)
        setIntent(antes)
        if (outro) onQuit()   // este processo é de um jogo só: fecha com tudo guardado, e a biblioteca abre o novo
    }

    override fun onQuit() {
        if (saindo) return
        saindo = true
        Ponto.desistiu = true
        Fim.noMaximo(40_000, "wiiu")   // o ponto do Wii U é grande
        runCatching { Movimento.para() }
        cortina("Guardando onde você parou…", null, null)
        Thread {
            colhe()
            runCatching { NativeSettings.saveSettings() }
            runCatching { guardando?.join(9000) }
            Ponto.guarda()
            AbertoMais.fechou(this, "wiiu")
            runOnUiThread {
                finish()
                window.decorView.postDelayed({ Fim.ja() }, 250)
            }
            Fim.noMaximo(1500, "wiiu")
        }.start()
    }

    /** O ponto não deu certo: o mesmo jogo, num processo limpo, pelo save dele */
    fun reabrePeloSave() {
        if (saindo) return
        saindo = true
        intent.putExtra(Contrato.RECOMECA, true).putExtra(AVISO, "O jogo não continuou do ponto exato, então abriu pelo save dele. Me avise em qual jogo foi")
        super.restartGame()
    }

    override fun restartGame() {
        saindo = true
        colhe()
        runCatching { NativeSettings.saveSettings() }
        Ponto.guarda()
        intent.removeExtra(AVISO)
        intent.putExtra(Contrato.RECOMECA, false)
        super.restartGame()
    }

    // ---- O que aparece por cima do jogo ----

    fun avisa(s: String) = runOnUiThread { Toast.makeText(this, s, Toast.LENGTH_LONG).show() }

    private fun dp(v: Int) = Math.round(v * resources.displayMetrics.density)

    fun cortina(texto: String, botao: String?, ao: (() -> Unit)?) {
        tiraCortina()
        val cabe = { LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT) }   // sem isto o cartão fica da largura do círculo
        val l = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(22), dp(28), dp(18))
            background = GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(0xF0101B2D.toInt()); setStroke(dp(1), 0xFF24405F.toInt()) }
        }
        l.addView(ProgressBar(this).apply { indeterminateTintList = android.content.res.ColorStateList.valueOf(0xFF2E9BFF.toInt()) }, LinearLayout.LayoutParams(dp(40), dp(40)))
        l.addView(TextView(this).apply { text = texto; setTextColor(0xFFEAF4FF.toInt()); setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f); gravity = Gravity.CENTER; setPadding(0, dp(14), 0, dp(8)) }, cabe())
        if (botao != null) l.addView(TextView(this).apply {
            text = botao; setTextColor(0xFF7CC4FF.toInt()); setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f); gravity = Gravity.CENTER; minHeight = dp(48)
            setPadding(dp(16), 0, dp(16), 0)
            isFocusable = true
            setOnClickListener { ao?.invoke(); text = "Abrindo pelo save…"; isEnabled = false }
        }, cabe())
        val f = FrameLayout(this).apply { setBackgroundColor(Color.argb(150, 4, 9, 18)); isClickable = true; addView(l, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)) }
        addContentView(f, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        cortina = f
    }

    fun tiraCortina() {
        val v = cortina ?: return
        cortina = null
        (v.parent as? ViewGroup)?.removeView(v)
    }

    companion object { private const val AVISO = "forja.aviso" }
}
