// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.movimento

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.net.wifi.WifiManager
import android.os.Process
import android.provider.Settings
import android.util.Base64
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import app.forja.core.celular.Celulares
import app.forja.core.celular.Certificado
import app.forja.core.celular.Navegador
import app.forja.core.celular.Recado
import app.forja.tela.ComCelular
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.LockSupport

/**
 * Celulares como controles num jogo aberto, igual em todos os consoles: a rede, a pergunta sobre um celular novo, uma linha por cima do jogo que diz quem falta, e a linha que
 * entrega o movimento ao motor. O que muda de um console para outro fica em [Console]. Só recebe da rede da casa, e um celular só vale depois do sim da pessoa.
 */
class CenaCelular(private val a: Activity, private val e: ComCelular.Escolha, private val jogo: String, private val console: Console) : Celulares.Dono {
    private val guardados = File(a.filesDir, "celulares.properties")
    private val desenho get() = console.desenho()
    val celulares by lazy { Celulares(e.pessoas, aparelho, jogo, desenho, this).also { c -> if (donos.first == jogo) c.guardados(donos.second) } }
    private var crescendo = false
    private var paginas: Navegador? = null
    private val aparelho = Settings.Global.getString(a.contentResolver, Settings.Global.DEVICE_NAME) ?: android.os.Build.MODEL
    private val frase = TextView(a).apply { setTextColor(0xFFEAF4FF.toInt()); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); gravity = Gravity.CENTER; maxWidth = dp(460) }
    /** O endereço do controle por IP, para a câmera de qualquer celular */
    private val quadro = ImageView(a).apply { visibility = View.GONE; contentDescription = "Código QR do controle por IP"; setBackgroundColor(-1); setPadding(dp(8), dp(8), dp(8), dp(8)) }
    private var noQuadro = ""
    /** O que a pessoa pode fazer quando o código não está na tela: ligar a chave, ou tentar de novo */
    private val botao = TextView(a).apply {
        visibility = View.GONE; setTextColor(0xFF06121F.toInt()); setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f); typeface = android.graphics.Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; minHeight = dp(44); setPadding(dp(20), dp(8), dp(20), dp(8)); isFocusable = false
        background = GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(0xFF6DB3FF.toInt()) }
    }
    /** A chave do console pode mudar em Ajustes com o jogo aberto: vale a de quando o jogo volta para a frente */
    @Volatile private var ip = e.ip
    /** Por que a página não abriu, em palavras para quem joga. null: está abrindo, ou já abriu */
    @Volatile private var motivo: String? = null
    private var abrindo: Thread? = null
    private val deNovo = Runnable { if (porta != null) mostra() }
    private val pilula = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
        addView(frase, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)); addView(quadro, LinearLayout.LayoutParams(dp(148), dp(148)).apply { topMargin = dp(8) })
        addView(botao, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8); bottomMargin = dp(4) })
        setPadding(dp(16), dp(8), dp(16), dp(8)); isFocusable = false
        background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(0xD8101B2D.toInt()); setStroke(dp(1), 0xFF24405F.toInt()) }
    }
    private val some = Runnable { pilula.visibility = View.GONE }
    private var porta: DatagramSocket? = null
    private var linhas: List<Thread> = emptyList()
    private var wifi: WifiManager.WifiLock? = null
    private var todos: WifiManager.MulticastLock? = null
    private var pergunta: AlertDialog? = null
    @Volatile private var descansa = false
    @Volatile private var entregador: Thread? = null
    private val enderecos = ConcurrentHashMap<String, InetSocketAddress>()

    init { a.addContentView(pilula, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(10) }) }
    private fun dp(v: Int) = Math.round(v * a.resources.displayMetrics.density)

    /** O menu do jogo abriu ou fechou, ou o jogo foi pausado */
    fun menu(aberto: Boolean) { descansa = aberto; a.runOnUiThread { mostra() } }

    /** O jogo voltou para a frente */
    fun volta() {
        para()
        val w = a.applicationContext.getSystemService(WifiManager::class.java)
        runCatching {
            wifi = w.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "forja:celular").apply { acquire() }
            todos = w.createMulticastLock("forja:celular").apply { acquire() }
        }.onFailure { Log.w("Forja", "celular: Wi-Fi", it) }
        val s = runCatching { DatagramSocket(null).apply { reuseAddress = true; broadcast = true; soTimeout = 200; bind(InetSocketAddress(Recado.PORTA)) } }
            .getOrElse { Log.w("Forja", "celular: porta", it); diz("O Wi-Fi não abriu para o celular"); oferece("Tentar de novo") { volta() }; return }
        porta = s
        celulares.desenho(desenho)
        ip = ComCelular.porIp(a, e.console)
        if (ip) abre(s)
        linhas = listOf(Thread({ escuta(s) }, "forja-celular"), Thread(::entrega, "forja-movimento")).onEach { it.start() }
        mostra()
    }

    /** Fora do jogo nada fica ligado */
    fun para() {
        val s = porta ?: return
        porta = null
        linhas.forEach { it.interrupt() }; linhas = emptyList()
        val n = synchronized(this) { paginas.also { paginas = null } }
        abrindo?.interrupt(); abrindo = null
        pilula.post { pilula.removeCallbacks(deNovo) }
        // as portas primeiro: a despedida fala com cada celular, e a próxima cena não pode esperar por ela. As páginas sabem do fim pelo close
        Thread { n?.largaPortas(); celulares.tchau { q, p -> if (!Navegador.meu(q)) manda(s, q, p) }; s.close(); n?.close() }.start()
        runCatching { wifi?.release() }; runCatching { todos?.release() }; wifi = null; todos = null
        a.runOnUiThread { runCatching { pergunta?.dismiss() }; pergunta = null }
        console.ligados(BooleanArray(e.pessoas))
    }

    /** A pessoa desligou o celular no menu, ou mudou como ele joga: outra cena toma o lugar desta */
    fun fecha() { donos = jogo to celulares.lugares(); para(); a.runOnUiThread { pilula.removeCallbacks(some); pilula.removeCallbacks(deNovo); (pilula.parent as? ViewGroup)?.removeView(pilula) } }

    /** O Nunchuk entrou ou saiu: os botões do celular mudam junto */
    fun refaz() { celulares.desenho(desenho); paginas?.desenho(desenho) }

    // ---- A rede ----

    /** O controle por IP: a página e a conversa dela com o jogo, só enquanto este jogo está na frente. Chamado na linha da tela */
    private fun abre(s: DatagramSocket) {
        abrindo?.interrupt()
        motivo = null
        abrindo = Thread({ serve(s) }, "forja-paginas").also { it.start() }   // o certificado nasce na primeira vez, e demora um pouco
        mostra()
    }
    /** Não desiste: enquanto o jogo está na frente, a página ou abre, ou a tela diz por que não e continua tentando */
    private fun serve(s: DatagramSocket) {
        val eu = Thread.currentThread()
        fun vale() = porta === s && !eu.isInterrupted
        try {
            while (vale()) {
                val x = runCatching { umaVez(s, ::vale) }.exceptionOrNull() ?: return
                if (x is InterruptedException) return
                Log.w("Forja", "celular: controle por IP", x)
                motivo = if (x is java.net.BindException) "outro programa está usando a porta do aparelho" else "o aparelho recusou a conexão"
                a.runOnUiThread { if (vale()) mostra() }
                Thread.sleep(5000)
            }
        } catch (_: InterruptedException) {}
    }
    private fun umaVez(s: DatagramSocket, vale: () -> Boolean) {
        val p = Navegador::class.java.getResourceAsStream("pagina.html")!!.use { it.readBytes() }
        val tls = runCatching { Certificado.contexto(File(a.filesDir, "controle-ip.p12")) }.onFailure { Log.w("Forja", "celular: página segura", it) }.getOrNull()
        val n = Navegador(celulares, this, aparelho, jogo, desenho, senha(), p, tls) { if (console.naHora) entregador?.let(LockSupport::unpark) }
        n.pressa { runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY) } }
        // o jogo de antes pode estar fechando a porta neste instante. Se ninguém a larga, serve outra: o endereço da tela é sempre o que vale
        for (i in 0..10) try { if (i < 10) n.liga() else { Log.w("Forja", "celular: a porta de sempre está ocupada"); n.ligaEmOutra() }; break } catch (x: java.net.BindException) { if (i == 10) throw x; Thread.sleep(300) }
        if (!synchronized(this) { vale().also { if (it) paginas = n } }) { n.close(); return }
        motivo = null
        Log.i("Forja", "celular: controle por IP em ${endereco()}, página segura ${tls != null}")
        a.runOnUiThread { if (porta === s) mostra() }
    }
    /** Vai dentro do código QR: quem o lê está diante da tela, e entra sem outra pergunta. É a mesma sempre, para o endereço guardado no celular continuar valendo */
    private fun senha(): String {
        val p = lista()
        p.getProperty("senha-ip")?.let { return it }
        val s = ByteArray(5).also { java.security.SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        p.setProperty("senha-ip", s)
        runCatching { guardados.outputStream().use { p.store(it, null) } }
        return s
    }
    private fun endereco() = paginas?.let { n -> numero()?.let { "http://$it:${n.porta()}" } }
    private fun desenha(s: String) {
        if (s == noQuadro) return
        noQuadro = s
        quadro.setImageBitmap(runCatching {
            val m = QRCodeWriter().encode(s, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M))
            val k = maxOf(1, dp(132) / m.width)
            Bitmap.createBitmap(IntArray(m.width * k * m.height * k) { i -> if (m.get(i % (m.width * k) / k, i / (m.width * k) / k)) 0xFF0A1420.toInt() else -1 }, m.width * k, m.height * k, Bitmap.Config.ARGB_8888)
        }.getOrNull())
    }

    private fun manda(s: DatagramSocket, quem: String, p: ByteArray) { if (Navegador.meu(quem)) paginas?.entrega(quem, p) else enderecos[quem]?.let { runCatching { s.send(DatagramPacket(p, p.size, it)) } } }

    private fun escuta(s: DatagramSocket) {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY) }
        val b = ByteArray(Recado.MAXIMO + 1)
        var cuidei = 0L
        while (porta === s) try {
            val t = System.nanoTime()
            if (t - cuidei > 500_000_000L) { cuidei = t; celulares.cuida(t) { q, p -> manda(s, q, p) } }
            val p = DatagramPacket(b, b.size)
            s.receive(p)
            val de = p.address
            // quem está fora da rede da casa não é controle
            if (!(de.isSiteLocalAddress || de.isLinkLocalAddress || de.isLoopbackAddress) || p.length > Recado.MAXIMO) continue
            val quem = "${de.hostAddress}:${p.port}"
            val r = celulares.chegou(b, p.length, quem, System.nanoTime())
            if (console.naHora) entregador?.let(LockSupport::unpark)
            if (r == null) continue
            if (enderecos.size > 64) enderecos.clear()
            enderecos[quem] = InetSocketAddress(de, p.port)
            manda(s, quem, r)
        } catch (_: SocketTimeoutException) {
        } catch (x: Exception) { if (porta === s) { Log.w("Forja", "celular: rede", x); runCatching { Thread.sleep(200) } } }
    }

    private fun entrega() {
        runCatching { Process.setThreadPriority(if (console.naHora) Process.THREAD_PRIORITY_URGENT_DISPLAY else Process.THREAD_PRIORITY_DISPLAY) }
        entregador = Thread.currentThread()
        val antes = IntArray(e.pessoas)
        var anotei = System.nanoTime()
        var vezes = 0
        try {
            while (!Thread.interrupted()) {
                val t = System.nanoTime()
                if (!descansa) console.manda(celulares, t)
                for (j in antes.indices) {
                    val agora = if (descansa) 0 else celulares.botoes(j)
                    if (descansa) console.celular(j, antes[j], 0, 0f, 0f, 0f, 0f) else console.celular(j, antes[j], agora, celulares.x(j), celulares.y(j), celulares.x2(j), celulares.y2(j))
                    antes[j] = agora
                }
                if (t - anotei > 10_000_000_000L) { anotei = t; for (j in antes.indices) if (celulares.ligado(j)) Log.i("Forja", "celular: jogador ${j + 1}, o Wi-Fi varia %.0f ms, atraso medido ${celulares.atraso(j)} ms, pior ${celulares.pior(j)} ms, $vezes entregas".format(java.util.Locale.ROOT, celulares.folgaMs(j))); vezes = 0 }
                vezes++
                // na hora: dorme o passo inteiro, mas uma medida que chega acorda a linha; nunca mais do que uma vez a cada 2 ms, com quatro celulares mandando
                if (console.naHora) { Thread.sleep(MENOS); LockSupport.parkNanos((PASSO - MENOS) * 1_000_000) } else Thread.sleep(PASSO)
            }
        } catch (_: InterruptedException) {}
        for (j in antes.indices) console.celular(j, antes[j], 0, 0f, 0f, 0f, 0f)
    }

    // ---- Quem é quem ----

    private fun lista() = Properties().apply { runCatching { guardados.inputStream().use(::load) } }
    override fun chave(quem: String): ByteArray? = lista().getProperty(quem)?.let { runCatching { Base64.decode(it.substringBefore(' '), Base64.NO_WRAP) }.getOrNull() }?.takeIf { it.size == 16 }
    override fun guarda(quem: String, nome: String, chave: ByteArray) {
        val p = lista()
        p.setProperty(quem, Base64.encodeToString(chave, Base64.NO_WRAP) + " " + nome)
        runCatching { guardados.outputStream().use { p.store(it, null) } }
    }
    override fun pergunta(quem: String, nome: String, codigo: String) = a.runOnUiThread {
        if (porta == null || a.isFinishing) return@runOnUiThread
        Log.i("Forja", "celular: um novo pede para entrar")
        runCatching { pergunta?.dismiss() }
        pergunta = AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Usar \"$nome\" como controle?").setMessage("O celular mostra este código?\n\n$codigo\n\nSe for igual, toque em Usar. Não precisa digitar nada, e só pergunto na primeira vez.")
            .setPositiveButton("Usar") { _, _ -> celulares.responde(quem, true) }.setNegativeButton("Não") { _, _ -> celulares.responde(quem, false) }.setCancelable(false).show()
            .also { d -> for (b in intArrayOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE)) d.getButton(b)?.setTextColor(0xFF6DB3FF.toInt()) }   // alguns motores os deixam escuros como o fundo
    }
    /** No controle por IP ninguém escolhe quantos jogam: cada celular que entra abre o lugar do próximo */
    override fun maisUm(agora: Boolean): Boolean {
        if (!ip || e.pessoas >= 4) return false
        if (agora) a.runOnUiThread { if (!crescendo && porta != null) { crescendo = true; Log.i("Forja", "celular: mais um lugar, ${e.pessoas + 1}"); console.maisUm() } }
        return true
    }
    override fun mudou() {
        val l = BooleanArray(e.pessoas) { celulares.ligado(it) }
        Log.i("Forja", "celular: ligados ${l.toList()}")
        a.runOnUiThread { console.ligados(l); mostra() }
    }

    private fun mostra() {
        val falta = (0 until e.pessoas).filter { !celulares.ligado(it) }
        pilula.removeCallbacks(some); pilula.removeCallbacks(deNovo)
        pilula.visibility = if (descansa) View.GONE else View.VISIBLE
        val site = if (ip && falta.isNotEmpty()) endereco() else null
        botao.visibility = View.GONE
        quadro.visibility = if (site == null) View.GONE else View.VISIBLE
        if (site != null) desenha(site + "/#k=" + senha())
        if (falta.isEmpty()) {
            frase.text = if (e.pessoas == 1) "${celulares.nome(0)} é o controle" + if (Recado.deitado(desenho)) "" else ". A posição de agora é o meio da tela" else quem()
            if (ip && e.pessoas < 4) endereco()?.let { frase.text = "${frase.text}\nPara mais um jogador, abra $it" }
            pilula.postDelayed(some, 5000)
        } else {
            val eu = numero()
            val ligados = e.pessoas - falta.size
            if (site != null) {
                val n = if (e.pessoas == 1) "Aponte a câmera do celular para o código" else if (ligados == 0) "Até ${e.pessoas} celulares: aponte a câmera de cada um para o código" else "${quem()}\nAinda cabe${if (falta.size == 1) " mais um celular" else "m mais ${falta.size} celulares"}: aponte a câmera para o código"
                frase.text = "$n\nou abra no navegador $site"
            } else if (ip) {
                val m = motivo
                frase.text = if (paginas != null) "Este aparelho está sem Wi-Fi. O código QR aparece aqui quando ele voltar" else if (m == null) "Abrindo o controle pelo navegador. O código QR aparece aqui" else "O controle pelo navegador não abriu: $m. Continuo tentando"
                if (paginas != null) pilula.postDelayed(deNovo, 2000) else if (m != null) oferece("Tentar de novo") { porta?.let(::abre) }
            } else {
                if (ComCelular.temIp(e.console)) oferece("Ligar o controle pelo navegador") { ComCelular.porIp(a, e.console, true); ip = true; porta?.let(::abre) }
                frase.text = (if (e.pessoas == 1) "Esperando o celular. Abra nele o Forja Controle, no mesmo Wi-Fi" else if (ligados == 0) "Esperando os celulares, até ${e.pessoas}. Abra em cada um o Forja Controle, no mesmo Wi-Fi" else "${quem()}\nAinda cabe${if (falta.size == 1) " mais um celular. Abra nele" else "m mais ${falta.size} celulares. Abra neles"} o Forja Controle") +
                if (eu == null) "" else "\nSe o celular não achar este aparelho, digite nele o endereço $eu"
            }
            if (ligados > 0) pilula.postDelayed(some, 10_000)   // quem já ligou pode jogar, com o aviso fora da frente
        }
    }
    private fun quem() = (0 until e.pessoas).filter { celulares.ligado(it) }.joinToString { "Jogador ${it + 1}: ${celulares.nome(it)}" }
    private fun oferece(s: String, faz: () -> Unit) { a.runOnUiThread { botao.text = s; botao.setOnClickListener { faz() }; botao.visibility = View.VISIBLE } }
    private fun diz(s: String) = a.runOnUiThread { pilula.removeCallbacks(some); pilula.visibility = View.VISIBLE; quadro.visibility = View.GONE; frase.text = s }
    private fun numero(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }.sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }.flatMap { it.inetAddresses.toList() }.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
    }.getOrNull()

    private companion object {
        const val PASSO = 4L; const val MENOS = 2L
        /** Os lugares da cena de antes, neste mesmo jogo aberto */
        var donos: Pair<String, Array<String?>> = "" to arrayOf()
    }
}
