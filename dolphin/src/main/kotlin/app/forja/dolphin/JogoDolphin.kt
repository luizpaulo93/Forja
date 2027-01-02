// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.dolphin

import android.content.DialogInterface
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import app.forja.core.Contrato
import app.forja.core.Fim
import app.forja.core.Pastas
import app.forja.core.Pastas.Console
import app.forja.core.movimento.JogosDeMovimento
import app.forja.tela.AbertoMais
import app.forja.tela.Abertura
import app.forja.tela.AjustesMais
import app.forja.tela.ComCelular
import app.forja.tela.Dolphin
import dev.peanuts.app.Qualidade
import dev.peanuts.ui.Sheet
import org.dolphinemu.dolphinemu.NativeLibrary
import org.dolphinemu.dolphinemu.activities.EmulationActivity
import org.dolphinemu.dolphinemu.features.input.model.ControllerInterface
import org.dolphinemu.dolphinemu.features.input.model.InputOverrider
import org.dolphinemu.dolphinemu.features.riivolution.model.RiivolutionPatches
import java.io.File

/** O jogo de Wii ou de GameCube: a tela do Dolphin, com o jeito do Forja de entrar, sair e voltar de onde parou */
class JogoDolphin : EmulationActivity() {
    var chave = ""
        private set
    var pasta = File("")
        private set
    /** A pasta do mod ou da tradução escolhida, com riivolution/ dentro. null: o jogo original */
    var mods: String? = null
        private set
    var recomeca = false
        private set
    private var nome = ""
    private var disco = 0
    private var revisao = 0
    @Volatile private var saindo = false
    @Volatile private var naFrente = false
    private var guardando: Thread? = null
    private var cortina: View? = null
    private var abertura: Abertura? = null
    private var pronto = false

    override fun onCreate(savedInstanceState: Bundle?) {
        chave = intent.getStringExtra(Contrato.SERIAL) ?: ""
        nome = intent.getStringExtra(Contrato.NOME) ?: ""
        pasta = File(intent.getStringExtra(Contrato.PASTA) ?: "")
        mods = intent.getStringExtra(Contrato.MODS)
        disco = intent.getIntExtra(Contrato.DISCO, 0)
        revisao = intent.getIntExtra(Contrato.REVISAO, 0)
        recomeca = intent.getBooleanExtra(Contrato.RECOMECA, false)
        val jogo = intent.getStringExtra(Contrato.JOGO)
        if (Iniciador.erro != null || jogo == null) {
            Toast.makeText(this, "O motor do Wii e do GameCube não abriu neste aparelho: ${Iniciador.erro}", Toast.LENGTH_LONG).show()
            super.onCreate(null)
            super.finish()
            return
        }
        pronto = true
        val c = if (intent.getStringExtra(Contrato.CONSOLE) == Console.GAMECUBE.name) Console.GAMECUBE else Console.WII
        SoDoJogo.escolhe(c, chave)
        Preparo.pasta = pasta
        Preparo.leva()
        if (c == Console.GAMECUBE) Preparo.saves(pasta) else MenuDoWii.poe(File(Dolphin.dados(), "Wii"))
        Movimento.prepara(this, nome)
        Controles.nome = nome
        InputOverrider.ligaTodos()
        Controles.aplica()
        Motor.pastas(File(pasta, Pastas.TEXTURAS).path + "/", mods?.let { "$it/" })
        AbertoMais.abriu(this, "dolphin", chave)
        val outro = intent.getStringExtra(Contrato.DISCO2)
        intent.putExtra(EXTRA_SELECTED_GAMES, if (outro == null) arrayOf(jogo) else arrayOf(jogo, outro)).putExtra(EXTRA_RIIVOLUTION, mods != null)
        // o processo é de uma abertura só. Se o Android o fechou e o traz de volta, o jogo liga de novo, no ponto guardado
        super.onCreate(null)
        intent.getStringExtra(AVISO)?.let(::avisa)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.postDelayed(relogio, 1000)
        ControllerInterface.devicesChanged.observe(this) { v -> if (v > 0) { window.decorView.removeCallbacks(ligou); window.decorView.postDelayed(ligou, 600) } }
        abertura = Abertura(this, intent.getStringExtra(Contrato.CAPA), nome, "Abrindo o jogo").also {
            addContentView(it, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            olha(0)
        }
        // depois da primeira vez a pessoa já sabe onde fica o menu
        val p = getSharedPreferences("dolphin", MODE_PRIVATE)
        if (!p.getBoolean("menu", false)) { p.edit().putBoolean("menu", true).apply(); avisa("Para abrir o menu, use o botão ou o gesto de voltar") }
    }

    private val ligou = Runnable {
        if (isDestroyed || saindo) return@Runnable
        val antes = Controles.quantos; val quem = Controles.quem
        Controles.aplica()
        // o Android avisa também quando a tela gira ou uma caneta chega perto. Os botões da tela, feitos de novo, soltariam o que está apertado e a mira
        if (Controles.quem != quem) { fragmento()?.refreshInputOverlay(); Movimento.registra() }
        if (Controles.quantos > antes) avisa(if (Controles.quantos == 1) "Controle ligado" else "Controle ligado. Agora são ${Controles.quantos} jogadores")
    }

    /** Um celular entrou ou saiu como controle: a mira passa a ser a dele, ou volta para o dedo */
    fun celularMudou() = runOnUiThread {
        if (isDestroyed || saindo) return@runOnUiThread
        Controles.aplica()
        fragmento()?.refreshInputOverlay(); Movimento.registra()
    }

    private val m = DoubleArray(4)
    private fun mede(): DoubleArray { runCatching { Motor.mede(m) }; return m }

    /** A tela de abertura sai na primeira imagem do jogo, ou quinze segundos depois de o motor ligar */
    private fun olha(ligado: Int) {
        window.decorView.postDelayed({
            if (isDestroyed || abertura == null) return@postDelayed
            val roda = Motor.estado() == Motor.RODANDO
            if (ligado > 75 || roda && mede()[0] > 0.5) tiraAbertura() else olha(if (roda) ligado + 1 else 0)
        }, 200)
    }
    private fun tiraAbertura() { abertura?.some(); abertura = null }

    override fun antesDeAbrir(): String? {
        if (mods != null) runCatching { ligaMods() }.onFailure { Log.w("Forja", "dolphin: mods", it) }
        val p = Ponto.abre(this)
        peloPonto = p != null
        Log.i("Forja", "dolphin: abrindo $chave, resolução ${Preparo.valor(Dolphin.RESOLUCAO)}, ponto ${p != null}, mods $mods")
        return p
    }

    /** Um mod novo já entra ligado, na primeira opção de cada parte. Depois que a pessoa escolher, vale a escolha dela */
    private fun ligaMods() {
        if (File(mods!!, "riivolution/config/${chave.take(4)}.xml").isFile) return
        val r = RiivolutionPatches(chave, revisao, disco)
        r.loadConfig()
        for (d in 0 until r.getDiscCount()) for (s in 0 until r.getSectionCount(d)) for (o in 0 until r.getOptionCount(d, s))
            if (r.getSelectedChoice(d, s, o) == 0 && r.getChoiceCount(d, s, o) > 0) r.setSelectedChoice(d, s, o, 1)
        r.saveConfig()
        if (r.getDiscCount() == 0) avisa("Este mod não é para esta versão do jogo, então ele abriu sem mudar nada")
    }

    // ---- De segundo em segundo: o tempo jogado, o ponto de tempo em tempo e a resolução do Automático ----

    private var vivo = 0
    private var lento = 0
    private var rodou = 0
    private var ultima = 0L

    private val relogio = object : Runnable {
        override fun run() {
            if (isDestroyed || saindo) return
            window.decorView.postDelayed(this, 1000)
            if (!naFrente || menuAberto || Motor.estado() != Motor.RODANDO) return
            val v = mede()
            if (v[1] > 0.5 && ++vivo == 5) Ponto.entrou()
            if (vivo == 2) { Movimento.comecou(naFrente, menuAberto); mostraNunchuk() }
            val s = ++Ponto.segundos
            olhaSeParou(v[0], v[1])
            if (peloPonto && !mexeu && s >= 10) { reabrePeloSave(); return }
            if (s % 30 == 0) Thread { anotaTempo(30_000) }.start()
            val t = Preparo.valor(Dolphin.TEMPO).toIntOrNull() ?: 0
            if (t > 0 && s % (t * 60) == 0) Thread { Ponto.guarda() }.start()
            regula(v[2])
        }
    }

    // ---- O jogo que para de vez: o motor continua ligado, mas nenhuma imagem nova chega ----

    /** As duas medidas só mudam quando o jogo manda uma imagem */
    private var fps = 0.0
    private var vps = 0.0
    private var semImagem = 0
    /** O jogo já mandou uma imagem nesta abertura */
    private var mexeu = false
    @Volatile private var peloPonto = false
    private var perguntou = false

    private fun olhaSeParou(f: Double, v: Double) {
        if (f != fps || v != vps) {
            fps = f; vps = v; semImagem = 0; Ponto.parado = false
            if (!mexeu) { mexeu = true; Log.i("Forja", "dolphin: a primeira imagem veio em ${Ponto.segundos} s") }
            return
        }
        if (++semImagem < 3 || !mexeu) return
        escura { preta ->
            if (semImagem < 3 || isDestroyed || saindo) return@escura
            Ponto.parado = preta
            if (preta && semImagem >= 8) parou()
        }
    }

    /** A imagem do jogo está toda preta? Os botões da tela não contam, porque estão por cima, em outra camada */
    private fun escura(diz: (Boolean) -> Unit) {
        val sv = findViewById<SurfaceView>(org.dolphinemu.dolphinemu.R.id.surface_emulation)
        if (sv == null || !sv.holder.surface.isValid) return
        val b = Bitmap.createBitmap(48, 27, Bitmap.Config.ARGB_8888)
        runCatching {
            PixelCopy.request(sv, b, { r ->
                if (r != PixelCopy.SUCCESS) return@request
                val p = IntArray(48 * 27); b.getPixels(p, 0, 48, 0, 0, 48, 27)
                diz(p.all { Color.red(it) < 14 && Color.green(it) < 14 && Color.blue(it) < 14 })
            }, Handler(Looper.getMainLooper()))
        }
    }

    /** Uma pergunta por abertura: pode ser só uma espera muito longa do jogo */
    private fun parou() {
        if (perguntou || saindo || isFinishing || isDestroyed) return
        perguntou = true
        Log.w("Forja", "dolphin: o jogo está parado, com a tela preta, ${Ponto.segundos} s depois de abrir")
        if (peloPonto && Ponto.segundos < 20) { reabrePeloSave(); return }   // parou logo depois de voltar: o ponto já foi guardado assim
        Sheet(Abertura.escuro(this)).setTitle("O jogo parou").setMessage("Ele ficou com a tela preta e não continua. O save do jogo está guardado.")
            .setPositiveButton("Voltar à biblioteca") { _, _ -> voltaABiblioteca(null) }
            .setNegativeButton("Abrir de novo") { _, _ -> reabrePeloSave(null) }
            .setNeutralButton("Esperar", null).show().also { d ->
                // o motor troca os botões das janelas pelos do tema dele, que são escuros
                for (b in intArrayOf(DialogInterface.BUTTON_POSITIVE, DialogInterface.BUTTON_NEGATIVE, DialogInterface.BUTTON_NEUTRAL)) d.getButton(b)?.setTextColor(0xFF6DB3FF.toInt())
            }
    }

    /** O jogo pediu outro título da memória do console, que não existe: dali ele não sai mais */
    override fun faltouTitulo(): Boolean { Ponto.parado = true; runOnUiThread { parou() }; return true }

    /** "Voltar ao menu do Wii", no menu do próprio jogo: aqui, o menu é a biblioteca */
    override fun onTitleChanged() {
        if (runCatching { NativeLibrary.GetCurrentGameID() }.getOrNull() == MenuDoWii.TITULO) voltaABiblioteca("Você saiu pelo menu do jogo. O save dele está guardado") else super.onTitleChanged()
    }

    private fun voltaABiblioteca(aviso: String?) {
        if (saindo) return
        saindo = true
        Log.i("Forja", "dolphin: de volta à biblioteca a pedido do jogo")
        Ponto.deixa()
        Fim.noMaximo(12_000, "dolphin")
        runCatching { Movimento.para() }
        cortina("Voltando à biblioteca…")
        aviso?.let(::avisa)
        Thread { fecha() }.start()
    }

    /** No Automático, a imagem baixa um degrau quando o jogo fica lento por muitos segundos. Se baixar não ajudar, o peso é do processador, e ela volta */
    private var antesDeBaixar = 0.0
    private var desistiu = false
    private var soma = 0.0
    private fun regula(velocidade: Double) {
        if (desistiu || velocidade <= 0.0 || Preparo.mais.nivel(this, chave) != Qualidade.AUTOMATICO) return
        if (++rodou < (if (dev.peanuts.app.Aparelho.fraco(this)) 12 else 20)) return      // os primeiros segundos são de efeitos novos
        val agora = Preparo.valor(Dolphin.RESOLUCAO).toIntOrNull() ?: return
        if (velocidade < 0.93) { lento++; soma += velocidade } else if (lento > 0) { lento--; soma *= lento / (lento + 1.0) }
        if (antesDeBaixar > 0 && rodou >= 45) {
            if (lento >= 8 && soma / lento < antesDeBaixar + 0.03) {
                desistiu = true
                poeResolucao(agora + 1)
                Log.i("Forja", "dolphin: baixar a resolução não ajudou, voltou para ${agora + 1}")
                return
            }
            antesDeBaixar = 0.0
        }
        if (lento < 8 || agora <= 1 || antesDeBaixar > 0) return
        antesDeBaixar = soma / lento
        lento = 0; soma = 0.0; rodou = 14
        poeResolucao(agora - 1)
        Log.i("Forja", "dolphin: velocidade ${"%.2f".format(antesDeBaixar)}, resolução ${agora - 1}")
    }
    private fun poeResolucao(n: Int) {
        Preparo.mais.opcoes(this).escreve(chave, "medido", n.toString())
        Preparo.leva()
        lento = 0; soma = 0.0
    }

    private fun anotaTempo(ms: Long) = runCatching {
        val f = File(filesDir, "mais-tempo/${SoDoJogo.console.name.lowercase()}-$chave")
        f.parentFile?.mkdirs()
        f.writeText(((runCatching { f.readText().trim().toLong() }.getOrNull() ?: 0L) + ms).toString())
    }

    override fun onResume() {
        if (pronto) runCatching { Preparo.leva(); Controles.aplica() }.onFailure { Log.w("Forja", "dolphin: ajustes", it) }
        super.onResume()
        if (pronto && NativeLibrary.IsGameMetadataValid()) { fragmento()?.refreshInputOverlay(); Movimento.registra() }
        naFrente = true
        if (botaoNunchuk != null) mostraNunchuk()
        Movimento.volta()
    }

    override fun menuMudou(aberto: Boolean) { Movimento.menu(aberto); mostraNunchuk() }

    // ---- O Nunchuk, que alguns jogos pedem para ligar ou tirar no meio ----

    private var botaoNunchuk: TextView? = null
    override val textoDoNunchuk get() = Controles.nunchuk()?.let { if (it) "Tirar o Nunchuk" else "Ligar o Nunchuk" }
    override fun trocaNunchuk() {
        closeMenu()
        Controles.trocaNunchuk()
        fragmento()?.refreshInputOverlay(); Movimento.registra()
        mostraNunchuk()
        avisa(if (Controles.nunchuk() == true) "Nunchuk ligado" else "Nunchuk tirado")
    }
    /** Nos jogos de esporte e de festa o pedido é comum, então o botão fica à mão, embaixo. Nos outros, está no menu */
    private fun mostraNunchuk() {
        val t = if (JogosDeMovimento.wii(chave, nome)?.danca == false) textoDoNunchuk else null
        if (botaoNunchuk == null && t != null) botaoNunchuk = TextView(this).apply {
            setTextColor(0xFFEAF4FF.toInt()); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); setPadding(dp(14), dp(8), dp(14), dp(8)); alpha = .6f
            background = GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(0xD0101B2D.toInt()); setStroke(dp(1), 0xFF2E9BFF.toInt()) }
            setOnClickListener { trocaNunchuk() }
        }.also { addContentView(it, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(10) }) }
        botaoNunchuk?.text = t
        botaoNunchuk?.visibility = if (t == null || menuAberto) View.GONE else View.VISIBLE
    }

    /** O Android pode encerrar o app daqui em diante, então o ponto é guardado já */
    override fun onPause() {
        super.onPause()
        naFrente = false
        Movimento.para()
        if (saindo || !pronto) return
        guardando = Thread { Ponto.guarda() }.apply { start() }
    }

    override fun onStop() {
        super.onStop()
        if (pronto) runCatching { guardando?.join(9000) }
    }

    override fun onNewIntent(intent: Intent) {
        val outro = intent.getStringExtra(Contrato.SERIAL) != chave || intent.getBooleanExtra(Contrato.RECOMECA, false)
        super.onNewIntent(intent)
        if (outro) sai()      // este processo é de um jogo só: fecha com tudo guardado, e a biblioteca abre o novo
    }

    override val textoDoCelular get() = if (Movimento.escolha == null) "Ligar o celular como controle" else "Celular como controle: ligado"
    override fun trocaCelular() {
        closeMenu()
        ComCelular.noMenu(this, SoDoJogo.console, chave, nome) { Movimento.muda(naFrente, menuAberto); mostraNunchuk() }
    }

    fun maisUmCelular() { ComCelular.maisUm(this, SoDoJogo.console, chave, nome); Movimento.muda(naFrente, menuAberto); mostraNunchuk() }

    override fun ajustesDoJogo() {
        closeMenu()
        startActivity(AjustesMais.intencao(this, SoDoJogo.console, chave, nome))
    }

    override fun sai() {
        if (saindo) return
        saindo = true
        Fim.noMaximo(20_000, "dolphin")
        runCatching { Movimento.para() }
        runCatching { closeMenu() }
        cortina("Guardando onde você parou…")
        Thread {
            runCatching { guardando?.join(6000) }
            runCatching { Ponto.guarda() }
            fecha()
        }.start()
    }

    /** Desligar o motor direito é o que põe o save do jogo no disco. Quando ele acaba, chama finish() */
    private fun fecha() {
        AbertoMais.fechou(this, "dolphin")
        if (Motor.estado() != Motor.DESLIGADO) {
            val t0 = System.nanoTime()
            NativeLibrary.StopEmulation()
            for (i in 0 until 160) { if (isFinishing) break; Thread.sleep(50) }
            Log.i("Forja", "dolphin: motor ${if (isFinishing) "desligado" else "ainda no estado ${Motor.estado()}"} em ${(System.nanoTime() - t0) / 1_000_000} ms")
        }
        runOnUiThread { if (!isFinishing) finish() }
    }

    override fun finish() {
        super.finish()
        if (!pronto) return
        Fim.noMaximo(1500, "dolphin")
        window.decorView.postDelayed({ Fim.ja() }, 300)
    }

    /** O ponto não deu certo: o mesmo jogo, num processo limpo, pelo save dele */
    private fun reabrePeloSave(aviso: String? = "O jogo não continuou do ponto exato, então abriu pelo save dele. Me avise em qual jogo foi") {
        if (saindo) return
        saindo = true
        Ponto.deixa()
        Log.w("Forja", if (aviso == null) "dolphin: a pessoa pediu para abrir de novo" else "dolphin: o jogo parou depois do ponto")
        Fim.noMaximo(12_000, "dolphin")
        startActivity(Intent(intent).setClassName(packageName, Contrato.REABRE).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(Contrato.RECOMECA, true).putExtra(Contrato.ATIVIDADE, javaClass.name).putExtra(Contrato.PROCESSO, ":dolphin")
            .putExtra(AVISO, aviso))
        Thread { fecha() }.start()
    }

    // ---- O que aparece por cima do jogo ----

    fun avisa(s: String) = runOnUiThread { Toast.makeText(this, s, Toast.LENGTH_LONG).show() }

    private fun dp(v: Int) = Math.round(v * resources.displayMetrics.density)

    private fun cortina(texto: String) {
        if (cortina != null) return
        val cabe = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        val l = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(22), dp(28), dp(18))
            background = GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(0xF0101B2D.toInt()); setStroke(dp(1), 0xFF24405F.toInt()) }
        }
        l.addView(ProgressBar(this).apply { indeterminateTintList = android.content.res.ColorStateList.valueOf(0xFF2E9BFF.toInt()) }, LinearLayout.LayoutParams(dp(40), dp(40)))
        l.addView(TextView(this).apply { text = texto; setTextColor(0xFFEAF4FF.toInt()); setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f); gravity = Gravity.CENTER; setPadding(0, dp(14), 0, dp(8)) }, cabe)
        cortina = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(150, 4, 9, 18)); isClickable = true
            addView(l, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        }.also { addContentView(it, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)) }
    }

    companion object { private const val AVISO = "forja.aviso" }
}
