// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.ps2

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.forja.core.Contrato
import app.forja.core.Contrato.BIOS
import app.forja.core.Contrato.JOGO
import app.forja.core.Contrato.NOME
import app.forja.core.Contrato.PASTA
import app.forja.core.Contrato.QUALIDADE
import app.forja.core.Contrato.RAIZ
import app.forja.core.Contrato.ROTA
import app.forja.core.Contrato.SERIAL
import app.forja.core.Contrato.TEXTURAS
import app.forja.core.SyncPs2
import com.armsx2.EmuState
import com.armsx2.GameInfo
import com.armsx2.bugreport.BugReport
import com.armsx2.config.ConfigStore
import com.armsx2.navigation.AppRoute
import com.armsx2.navigation.SettingsCategory
import com.armsx2.navigation.UiNavigator
import com.armsx2.runtime.MainActivityRuntime
import kotlinx.coroutines.delay
import kr.co.iefriends.pcsx2.NativeApp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Entre a tela do Forja e o núcleo de PS2. O Forja abre a atividade do ARMSX2 com um jogo ou com uma página de ajustes; aqui o núcleo recebe as pastas
 * do Forja no lugar do assistente dele, e a atividade fecha sozinha quando o jogo ou a página termina, de volta para a biblioteca.
 */
object Ponte {
    private const val TAG = "Forja"

    private var ativa by mutableStateOf(false)
    private var jogo by mutableStateOf<String?>(null)
    private var nome by mutableStateOf("")
    private var capa: String? = null
    private var rota by mutableStateOf<AppRoute?>(null)
    /** Aberto pela biblioteca do Forja só para uma página de ajustes */
    val pagina: Boolean get() = ativa && rota != null

    private var rodou = false
    private var texturas = false
    private var jogoDaPagina: String? = null
    private var pasta: File? = null
    private var qualidade: String? = null
    private var avisos: File? = null
    private var serial: String? = null
    private var dados: File? = null

    /** O celular como controle. A parte que fala com ele mora no app (CelularPs2), que enxerga este módulo e o das telas */
    interface Celular {
        /** Quantos celulares este jogo espera, e se um controle ligado é outro jogador */
        fun quantos(c: Context, serial: String, nome: String): Int
        fun outroJogador(c: Context, serial: String, nome: String): Boolean
        fun resumo(c: Context, serial: String, nome: String): String
        fun titulo(): String
        fun noMenu(a: Activity, serial: String, nome: String)
        fun comecou(a: Activity, serial: String, nome: String)
        fun menu(aberto: Boolean)
        fun volta()
        fun para()
    }
    private val celular: Celular? by lazy { runCatching { Class.forName("app.forja.ps2.CelularPs2").getField("INSTANCE").get(null) as Celular }.onFailure { Log.w(TAG, "celular: $it") }.getOrNull() }
    /** Os jogadores que o jogo terá ao ligar, com os controles que já estão ligados */
    @JvmStatic
    fun jogadores(controles: Int): Int {
        val a = MainActivityRuntime.instance; val s = serial
        val n = if (a == null || s == null) 0 else celular?.quantos(a, s, nome) ?: 0
        return if (n > 0 && controles > 0 && celular!!.outroJogador(a!!, s!!, nome)) controles + n else maxOf(controles, n)
    }
    val tituloDoCelular get() = serial?.let { celular?.titulo() }
    fun resumoDoCelular(c: Context) = serial?.let { celular?.resumo(c, it, nome) }.orEmpty()
    fun celularNoMenu() { val a = MainActivityRuntime.instance ?: return; serial?.let { celular?.noMenu(a, it, nome) } }
    fun celularVolta() { if (ativa && !pagina) celular?.volta() }
    fun celularPara() { celular?.para() }

    /** Antes do onCreate do ARMSX2, que lê as preferências dele: o núcleo já nasce apontado para as pastas do Forja */
    @JvmStatic
    fun antes(a: Activity, i: Intent?) {
        val raiz = i?.getStringExtra(RAIZ)?.let(::File) ?: return
        ativa = true
        rodou = false
        desde = 0L
        sujo = false
        retomada = 0
        val disco = i.getStringExtra(JOGO)
        // Com uma página pedida o jogo não começa, mas ela precisa do disco dele: o banco de jogos e os patches olham o arquivo
        jogo = disco.takeIf { i.getStringExtra(ROTA) == null }
        jogoDaPagina = disco
        nome = i.getStringExtra(NOME).orEmpty()
        capa = i.getStringExtra(Contrato.CAPA)
        pasta = i.getStringExtra(PASTA)?.let(::File)
        serial = i.getStringExtra(SERIAL)
        qualidade = i.getStringExtra(QUALIDADE)
        avisos = File(a.filesDir, "ps2-qualidade")
        texturas = i.getBooleanExtra(TEXTURAS, false)
        dados = File(raiz, app.forja.core.Pastas.DADOS).apply { mkdirs() }
        val bios = i.getStringExtra(BIOS)?.let(::File)?.let { trazBios(a, it) }
        val prefs = a.getSharedPreferences("ARMSX2", Context.MODE_PRIVATE)
        prefs.edit().apply {
            putString("systemDir", dados!!.path)
            putString("romsDirs", JSONArray(listOf(File(raiz, app.forja.core.Pastas.JOGOS).path)).toString())
            if (bios != null) putString("bios", bios.path)
            putBoolean("setupComplete", true)
            // Um cartão por jogo, com o nome do código dele: é o que a pasta Saves de cada jogo guarda. Só o ponto de partida, a escolha é de quem joga
            if (!prefs.contains("memcard.perGame")) putBoolean("memcard.perGame", true)
            if (!prefs.contains("ui.libraryMusic")) putBoolean("ui.libraryMusic", false)
            if (!prefs.contains("tv.mode")) putBoolean("tv.mode", false)   // a TV espelha, como sempre foi: o modo TV dele leva o app inteiro para lá, e fica à escolha de quem joga
            putInt("driver.offerSettledVersion", com.armsx2.BuildConfig.VERSION_CODE)   // sem oferta de baixar driver
            if (jogo != null) putBoolean("ui.exitToLauncherExternal", true)
            // De onde parou: a escolha é a do Forja, e só é escrita quando muda, para valer o que a pessoa acertar depois nos menus do núcleo
            val guarda = i.getBooleanExtra(Contrato.GUARDAR, true).toString()
            if (prefs.getString("forja.guardar", null) != guarda) {
                putString("forja.guardar", guarda).putBoolean("autoSaveOnExit", guarda == "true").putInt("autoSaveIntervalMin", if (guarda == "true") 10 else 0)
            }
            putBoolean("autoLoadOnBoot", i.getBooleanExtra(Contrato.RETOMAR, false))
        }.commit()
        i.data = jogo?.let { Uri.fromFile(File(it)) }
    }

    // ---- O ponto exato em que o jogo parou ----

    private var desde = 0L                       // quando o jogo começou a rodar nesta abertura
    private var sujo = false                     // rodou depois do último ponto guardado
    private var retomada by mutableStateOf(0)    // 1: voltando ao ponto; 2: voltou; 3: não deu

    /** O jogo está rodando (começo, ou volta de uma pausa) */
    @JvmStatic
    fun rodando() { if (desde == 0L) desde = android.os.SystemClock.elapsedRealtime(); sujo = true }
    @JvmStatic
    fun retomando() { retomada = 1 }
    @JvmStatic
    fun retomou(ok: Boolean) {
        retomada = if (ok) 2 else 3
        desde = android.os.SystemClock.elapsedRealtime()
        if (!ok) MainActivityRuntime.instance?.let {
            com.armsx2.ui.ps2.ps2Toast(it, "Não deu para voltar ao ponto exato. O jogo abriu pelo save dele, e o ponto continua guardado.", long = true)
        }
        Log.i(TAG, "ponto exato: " + if (ok) "voltou" else "não abriu, " + runCatching { NativeApp.getLastStateLoadError() }.getOrNull())
    }

    /** Um ponto novo só entra no lugar do anterior quando já há jogo nele: não durante a volta, nem no primeiro minuto de uma abertura do zero */
    @JvmStatic
    fun podeGuardar(): Boolean = !ativa || !pagina && desde != 0L && retomada != 1 && (retomada == 2 || android.os.SystemClock.elapsedRealtime() - desde > 60_000)

    /** Outro app na frente, ou a tela apagada: o Android pode encerrar o jogo sem avisar */
    @JvmStatic
    fun saiuDaFrente() {
        celularPara()
        if (!ativa || pagina || !sujo || !podeGuardar() || !MainActivityRuntime.prefs.getBoolean("autoSaveOnExit", false)) return
        sujo = false
        MainActivityRuntime.guardaPonto { ok -> if (!ok) sujo = true; Log.i(TAG, "ponto exato: " + if (ok) "guardado" else "não foi guardado agora") }
    }

    /** Depois do onCreate: a página pedida abre no lugar da biblioteca do ARMSX2 */
    @JvmStatic
    fun depois(i: Intent?) {
        if (!ativa) return
        rota = i?.getStringExtra(ROTA)?.let(::rotaDe)
        rota?.let { UiNavigator.navigate(it) }
    }

    /** "graficos", "cartoes"… e, com o jogo nos extras, a página dele */
    private fun rotaDe(r: String): AppRoute {
        val doJogo = serial?.let { s ->
            GameInfo(uri = jogoDaPagina?.let { Uri.fromFile(File(it)) } ?: Uri.EMPTY, title = nome.ifEmpty { s }, serial = s)
        }
        return when (r) {
            "cartoes" -> AppRoute.MemoryCardManager(doJogo)
            "saves" -> AppRoute.SaveManager(serial)
            "controles" -> AppRoute.ControllerManager
            "patches" -> AppRoute.PatchManager
            "texturas" -> AppRoute.TextureManager
            "bios" -> AppRoute.BiosManager(doJogo)
            "conquistas" -> AppRoute.Achievements
            "idioma" -> AppRoute.Language
            "sobre" -> AppRoute.About
            else -> AppRoute.Settings(SettingsCategory.entries.firstOrNull { it.name.equals(r, ignoreCase = true) } ?: SettingsCategory.General, doJogo)
        }
    }

    /** O núcleo lê a BIOS da pasta privada do app, com os arquivos que a acompanham (rom1, rom2, erom, nvm, mec) */
    private fun trazBios(a: Activity, origem: File): File? = runCatching {
        val destino = File(a.getExternalFilesDir(null) ?: a.dataDir, "bios").apply { mkdirs() }
        val base = origem.nameWithoutExtension
        origem.parentFile?.listFiles { f -> f.isFile && f.nameWithoutExtension.equals(base, ignoreCase = true) && f.length() <= 16L shl 20 }?.forEach { f ->
            val d = File(destino, f.name)
            // A memória da BIOS (nvm) é escrita pelo núcleo: a dele não é trocada pela original
            val memoria = f.extension.lowercase() in setOf("nvm", "mec")
            if (!d.isFile || !memoria && d.length() != f.length()) f.copyTo(d, overwrite = true)
        }
        File(destino, origem.name).takeIf { it.isFile && it.length() > 0 }
    }.onFailure { Log.w(TAG, "BIOS: $it") }.getOrNull()

    /**
     * Na linha que inicia o jogo, com o núcleo pronto e nenhum disco aberto: os .pnach de Mods, Traducoes e Dublagem entram onde o núcleo os procura (o nome
     * leva o CRC do disco) e são ligados. Os que são trapaças para o núcleo pedem as trapaças ligadas nos ajustes deste jogo
     */
    @JvmStatic
    fun antesDoJogo(disco: String, serialDoDisco: String?) {
        serial?.takeIf { it.equals(serialDoDisco, ignoreCase = true) }?.let { s -> runCatching { nivel(s) }.onFailure { Log.w(TAG, "qualidade de $s: $it") } }
        val p = pasta ?: return
        val d = dados ?: return
        val s = serial?.takeIf { it.equals(serialDoDisco, ignoreCase = true) } ?: return
        runCatching {
            val crc = com.armsx2.DiscIdentity.crcOf(com.armsx2.DiscIdentity.nativePath(Uri.parse(disco)))
            val postos = SyncPs2.pnach(p, d, s, crc)
            for (trapaca in listOf(false, true)) {
                val nomes = postos.filter { it.trapaca == trapaca }.flatMap { rotulos(it.destino) }.distinct()
                if (nomes.isNotEmpty()) NativeApp.setEnabledPatches(trapaca, nomes.toTypedArray(), nomes.toTypedArray(), emptyArray(), s, crc)
            }
            val o = ConfigStore.loadOverrides(s) ?: JSONObject()
            if (postos.any { it.trapaca } && !o.optBoolean("enableCheats", false)) ConfigStore.saveOverrides(s, o.put("enableCheats", true))
            // As texturas que o Forja instalou: ligadas na primeira vez, e depois vale o que estiver nos ajustes do jogo
            if (texturas && !o.has("loadTextureReplacements")) ConfigStore.saveOverrides(s, o.put("loadTextureReplacements", true))
            Log.i(TAG, "$s ($crc): ${postos.size} arquivo(s) .pnach da pasta do jogo")
        }.onFailure { Log.w(TAG, "patches de $s: $it") }
    }

    /**
     * O nível de Qualidade pedido pela biblioteca, escrito nos ajustes deste jogo uma vez por escolha: a resolução e o ajuste automático de desempenho, que mede e
     * corrige sozinho. O que a pessoa muda depois, dentro do jogo, vale: a biblioteca passa a mostrar Avançado até ela escolher um nível de novo
     */
    private fun nivel(s: String) {
        val (n, quando, vezes) = qualidade?.split(":")?.takeIf { it.size == 3 }?.map { it.toLong() } ?: return
        val prefs = MainActivityRuntime.prefs
        val chave = "forja.qualidade.$s"
        val antes = prefs.getString(chave, null)
        val pedido = "$n:$quando"
        if (n == 5L) { prefs.edit().putString(chave, pedido).commit(); return }
        val auto = n == 0L
        val o = ConfigStore.loadOverrides(s) ?: JSONObject()
        val vale = ConfigStore.resolveForGame(s)
        val mudado = when {
            antes == pedido && auto -> !vale.emuCore.autoTune
            antes == pedido -> vale.output.upscaleFloat != vezes.toFloat() || vale.emuCore.autoTune
            antes == null && quando == 0L -> o.has("upscaleFloat") || o.has("autoTune")   // já havia escolhas neste jogo antes do menu existir
            else -> false
        }
        if (mudado) { avisos?.let { it.mkdirs(); File(it, s).writeText("5") }; return }
        if (antes == pedido) return
        ConfigStore.saveOverrides(s, o.put("upscaleFloat", vezes.toDouble()).put("autoTune", auto))
        prefs.edit().putString(chave, pedido).commit()
        Log.i(TAG, "$s: qualidade $pedido, ${vezes}x")
    }

    /** A tarefa do Forja na frente, na tela em que ela ficou */
    @JvmStatic
    fun volta(a: Activity) {
        if (!ativa) return
        runCatching {
            a.getSystemService(android.app.ActivityManager::class.java).appTasks
                .firstOrNull { t -> t.taskInfo?.baseActivity?.className.orEmpty().let { it.isNotEmpty() && !it.startsWith("com.armsx2.") } }
                ?.moveToFront()
        }.onFailure { Log.w(TAG, "volta: $it") }
    }

    private val SECAO = Regex("(?m)^\\s*\\[(.+?)]\\s*$")
    private fun rotulos(f: File): List<String> =
        SECAO.findAll(f.readText(Charsets.ISO_8859_1)).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.toList()

    /** Por cima de tudo menos dos avisos do núcleo: a espera enquanto o jogo abre, e a volta para o Forja quando ele termina ou a página fecha */
    @Composable
    fun Camada(a: Activity) {
        if (!ativa) return
        val estado = MainActivityRuntime.eState.value
        val falha = BugReport.bootFailure
        val cartao = MainActivityRuntime.memoryCardRecovery.value.isNotEmpty() || MainActivityRuntime.dataRootUnavailable.value != null
        if (rota != null) {
            LaunchedEffect(UiNavigator.route.value) { if (UiNavigator.route.value == AppRoute.Home) a.finish() }
            return
        }
        if (jogo == null) return
        // O tempo de jogo, que a biblioteca mostra em Continuar: só enquanto o jogo roda, de meio em meio minuto
        LaunchedEffect(estado) {
            val f = serial?.let { File(a.filesDir, "ps2-tempo/$it") } ?: return@LaunchedEffect
            while (estado == EmuState.RUNNING) {
                delay(30_000)
                runCatching { f.parentFile?.mkdirs(); f.writeText(((f.takeIf { it.isFile }?.readText()?.trim()?.toLongOrNull() ?: 0L) + 30_000L).toString()) }
            }
        }
        LaunchedEffect(estado, falha) {
            serial?.let { s -> if (estado == EmuState.RUNNING) celular?.comecou(a, s, nome) else if (estado == EmuState.STOPPED) celular?.para() }
            celular?.menu(estado != EmuState.RUNNING)
            if (estado == EmuState.RUNNING || estado == EmuState.PAUSED) rodou = true
            else if (estado == EmuState.STOPPED && rodou && falha == null) {
                delay(1500)   // um reinício passa por parado
                a.finish()
            }
        }
        // A tela de abertura fica até a imagem do jogo tomar o lugar da biblioteca do núcleo, que não é para aparecer; parado depois de rodar, só o azul, até fechar
        var cobre by androidx.compose.runtime.remember { mutableStateOf(true) }
        LaunchedEffect(estado) { if (estado == EmuState.RUNNING && cobre) { delay(700); cobre = false } }
        if ((estado == EmuState.STOPPED || estado == EmuState.RUNNING && (cobre || retomada == 1)) && falha == null && !cartao) Box(
            Modifier.fillMaxSize().background(Color(0xFF103A86)),
        ) {
            if (estado != EmuState.STOPPED || !rodou) Abertura(Modifier.fillMaxSize(), if (retomada == 1) "Voltando para onde você parou" else "Abrindo o jogo")
        }
    }

    /** A tela de abertura, a mesma de todos os consoles (app.forja.tela.Abertura). O desenho mora no outro módulo, que este não enxerga ao compilar */
    @Composable
    private fun Abertura(m: Modifier, linha: String) {
        androidx.compose.runtime.key(linha) {
            androidx.compose.ui.viewinterop.AndroidView(modifier = m, factory = { c ->
                runCatching {
                    Class.forName("app.forja.tela.Abertura").getConstructor(Context::class.java, String::class.java, String::class.java, String::class.java)
                        .newInstance(c, capa, nome, linha) as android.view.View
                }.getOrElse { android.widget.ProgressBar(c) }
            })
        }
    }
}
