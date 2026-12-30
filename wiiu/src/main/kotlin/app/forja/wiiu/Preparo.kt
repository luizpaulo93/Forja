// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.wiiu

import android.content.Context
import android.util.Log
import app.forja.core.Contrato
import app.forja.core.Pastas
import app.forja.tela.Opcoes
import app.forja.tela.WiiU
import dev.peanuts.app.Drivers
import dev.dfd.fractal.common.android.context.internalFolder
import dev.dfd.fractal.common.customdrivers.DriverGuard
import dev.dfd.fractal.common.io.unzip
import dev.dfd.fractal.common.settings.AppSettingsStore
import dev.dfd.fractal.games.profile.PackOption
import dev.dfd.fractal.games.profile.PackSetting
import dev.dfd.fractal.games.profile.fpsSetting
import dev.dfd.fractal.games.profile.loadGamePacks
import dev.dfd.fractal.games.profile.resolutionSetting
import dev.dfd.fractal.nativeinterface.NativeEmulation
import dev.dfd.fractal.nativeinterface.NativeFrameGen
import dev.dfd.fractal.nativeinterface.NativeGameTitles
import dev.dfd.fractal.nativeinterface.NativeGameTitles.DriverSettingMode
import dev.dfd.fractal.nativeinterface.NativeGraphicPacks
import dev.dfd.fractal.nativeinterface.NativeSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.math.abs

/** Leva os ajustes do Forja ao motor, e traz de volta o que a pessoa mudou no menu do jogo, para os dois lados dizerem sempre a mesma coisa */
object Preparo {
    private const val TAG = "Forja"

    /** Uma opção do Forja e onde ela mora no motor */
    private class Liga(val q: Opcoes.Opcao, val le: () -> String, val poe: (String) -> Unit)

    private fun n(q: Opcoes.Opcao, le: () -> Int, poe: (Int) -> Unit) = Liga(q, { le().toString() }, { v -> v.toIntOrNull()?.let(poe) })
    private fun b(q: Opcoes.Opcao, le: () -> Boolean, poe: (Boolean) -> Unit) = Liga(q, { if (le()) "1" else "0" }, { v -> poe(v == "1") })

    private val globais = listOf(
        n(WiiU.PROPORCAO, NativeSettings::getFullscreenScaling, NativeSettings::setFullscreenScaling),
        n(WiiU.FILTRO, NativeSettings::getUpscalingFilter, NativeSettings::setUpscalingFilter),
        n(WiiU.NITIDEZ, NativeSettings::getUpscalingSharpness, NativeSettings::setUpscalingSharpness),
        n(WiiU.DINAMICA, NativeSettings::getDrsMode, NativeSettings::setDrsMode),
        n(WiiU.RITMO, NativeSettings::getSmartFramePacer, NativeSettings::setSmartFramePacer),
        n(WiiU.SINCRONIA, { NativeSettings.getVsyncMode().coerceAtLeast(1) }, NativeSettings::setVsyncMode),
        b(WiiU.SOMBREADORES, NativeSettings::getAsyncShaderCompile, NativeSettings::setAsyncShaderCompile),
        b(WiiU.BATERIA, NativeSettings::getSaveBattery, NativeSettings::setSaveBattery),
        n(WiiU.VOLUME, { NativeSettings.getAudioDeviceVolume(true) }, { NativeSettings.setAudioDeviceVolume(it, true) }),
        n(WiiU.SOMPAD, NativeSettings::getMixPadAudioToTvMode, NativeSettings::setMixPadAudioToTvMode),
        n(WiiU.IDIOMA, NativeSettings::getConsoleLanguage, NativeSettings::setConsoleLanguage),
        Liga(WiiU.GERADOR, { if (NativeFrameGen.isEnabled()) NativeFrameGen.getMultiplier().toString() else "0" }, { v ->
            val x = v.toIntOrNull() ?: 0
            if (x > 1) {
                NativeFrameGen.setTargetRate(0)
                NativeFrameGen.setMultiplier(x)
            }
            NativeFrameGen.setEnabled(x > 1)
        }),
        n(WiiU.TAMANHO, { Math.round(sobreposta().scale * 100) }, { x -> muda { it.copy(inputOverlaySettings = it.inputOverlaySettings.copy(scale = x / 100f)) } }),
        n(WiiU.FORCA, { sobreposta().alpha }, { x -> muda { it.copy(inputOverlaySettings = it.inputOverlaySettings.copy(alpha = x)) } }),
        b(WiiU.VIBRA, { sobreposta().isVibrateOnTouchEnabled }, { x -> muda { it.copy(inputOverlaySettings = it.inputOverlaySettings.copy(isVibrateOnTouchEnabled = x)) } }),
        Liga(WiiU.TOQUE, { when (sobreposta().isOverlayEnabled) { null -> "auto"; true -> "sim"; false -> "nao" } }, { v ->
            val x = when (v) { "sim" -> true; "nao" -> false; else -> null }
            muda { it.copy(inputOverlaySettings = it.inputOverlaySettings.copy(isOverlayEnabled = x)) }
        }),
        b(WiiU.MEDIDOR, { todos().performanceHud.enabled }, { x -> muda { it.copy(performanceHud = it.performanceHud.copy(enabled = x)) } }),
    )

    private fun doJogo(id: Long) = listOf(
        n(WiiU.CPU, { NativeGameTitles.getCpuModeForTitle(id) }, { NativeGameTitles.setCpuModeForTitle(id, it) }),
        n(WiiU.GAMEPAD, { NativeGameTitles.getPadDisplayModeForTitle(id) }, { NativeGameTitles.setPadDisplayModeForTitle(id, it) }),
    )

    private fun todos() = runBlocking { AppSettingsStore.dataStore.data.first() }
    private fun sobreposta() = todos().inputOverlaySettings
    private fun muda(f: (dev.dfd.fractal.common.settings.AppSettings) -> dev.dfd.fractal.common.settings.AppSettings) {
        runBlocking { AppSettingsStore.dataStore.updateData { f(it) } }
    }

    /** O que o motor tinha depois da última vez que os ajustes foram levados: o que mudou desde então foi a pessoa */
    private val levado = HashMap<String, String>()

    @Synchronized
    fun leva(c: Context, jogo: String?, id: Long) {
        levado.clear()
        for (l in globais + if (id != 0L) doJogo(id) else emptyList()) try {
            val v = WiiU.valor(c, jogo, l.q)
            if (l.le() != v) l.poe(v)
            levado[l.q.chave] = l.le()
        } catch (e: Exception) {
            Log.w(TAG, "wiiu: ${l.q.chave}", e)
        }
    }

    @Synchronized
    fun colhe(c: Context, jogo: String?, id: Long) {
        for (l in globais + if (id != 0L) doJogo(id) else emptyList()) try {
            val antes = levado[l.q.chave] ?: continue
            val agora = l.le()
            if (agora == antes) continue
            levado[l.q.chave] = agora
            val v = if (agora in l.q.valores) agora else agora.toIntOrNull()?.let { x -> l.q.valores.minByOrNull { abs((it.toIntOrNull() ?: 9999) - x) } } ?: continue
            if (WiiU.valor(c, jogo, l.q) != v) WiiU.MAIS.muda(c, jogo, l.q, v)
        } catch (e: Exception) {
            Log.w(TAG, "wiiu: ${l.q.chave}", e)
        }
    }

    fun id(chave: String?): Long = if (chave != null && chave.length == 16) runCatching { java.lang.Long.parseUnsignedLong(chave, 16) }.getOrDefault(0L) else 0L

    // ---- Antes de o jogo abrir, fora da linha da tela ----

    fun antes(caminho: String) {
        val a = Ponto.tela ?: return
        val c = a.applicationContext
        val dados = c.internalFolder()
        if (Dados.daPessoa(dados)) runCatching { NativeEmulation.reloadDiscKeys() }
        dll()
        val id = id(a.chave)
        val falhou = driverQueFalhou(a, c)
        val pasta = a.pasta
        extras(File(pasta, Pastas.UPDATES), 0)
        extras(File(pasta, Pastas.DLC), 0)
        if (mods(c, pasta, a.chave, dados)) NativeGraphicPacks.refreshGraphicPacks()
        leva(c, a.chave, id)
        a.intent.getStringExtra(Contrato.DRIVER_ENV)?.split('=', limit = 2)?.takeIf { it.size == 2 }?.let { (n, v) -> runCatching { android.system.Os.setenv(n, v, true) } }
        driver(id, a.intent.getStringExtra(Contrato.DRIVER)?.takeIf { it.isNotEmpty() && falhou != a.chave })
        if (id != 0L) {
            pacote(c, id, "res", WiiU.valor(c, a.chave, WiiU.RESOLUCAO)) { it.resolutionSetting() }
            pacote(c, id, "fps", WiiU.valor(c, a.chave, WiiU.QUADROS)) { it.fpsSetting() }
        }
        NativeSettings.saveSettings()
        Log.i(TAG, "wiiu: abrindo $caminho, resolução ${WiiU.valor(c, a.chave, WiiU.RESOLUCAO)}, efeitos em segundo plano ${NativeSettings.getAsyncShaderCompile()}")
    }

    /** As atualizações e o DLC da pasta do jogo entram na lista do motor, que escolhe a versão mais nova */
    private fun extras(d: File, fundo: Int) {
        val l = d.listFiles() ?: return
        val pastas = l.filter { it.isDirectory }.map { it.name.lowercase() }
        if ("code" in pastas && "content" in pastas && "meta" in pastas || l.any { it.name.equals("title.tmd", true) }) {
            NativeGameTitles.addTitleFromPath(d.path)
            return
        }
        for (f in l) when {
            f.name.startsWith(".") -> Unit
            f.isDirectory -> if (fundo < 4) extras(f, fundo + 1)
            f.extension.lowercase() in setOf("wua", "wud", "wux") -> NativeGameTitles.addTitleFromPath(f.path)
        }
    }

    /** Os pacotes de Mods, Traduções e Dublagem vão para a pasta de pacotes do motor. Um pacote novo já entra ligado; se a pessoa o desligar, fica desligado */
    private fun mods(c: Context, pasta: File, chave: String, dados: File): Boolean {
        val destino = File(dados, "graphicPacks/forja-$chave")
        val achados = ArrayList<File>()
        fun anda(d: File, fundo: Int) {
            val l = d.listFiles() ?: return
            if (l.any { it.isFile && it.name.equals("rules.txt", true) }) { achados += d; return }
            for (f in l) if (!f.name.startsWith(".")) {
                if (f.isDirectory && fundo < 4) anda(f, fundo + 1) else if (f.isFile && f.extension.equals("zip", true)) achados += f
            }
        }
        for (p in arrayOf(Pastas.MODS, Pastas.TRADUCOES, Pastas.DUBLAGEM)) anda(File(pasta, p), 0)
        val marca = achados.sortedBy { it.path }.joinToString("\n") { f -> "${f.path}|" + if (f.isFile) "${f.length()}|${f.lastModified()}" else f.walkTopDown().filter { it.isFile }.sumOf { it.length() * 31 + it.lastModified() } }
        val guardada = File(c.filesDir, "wiiu-mods/$chave")
        val antes = runCatching { guardada.readText() }.getOrDefault("")
        if (marca == antes) return false
        destino.deleteRecursively()
        for (f in achados) runCatching {
            val alvo = File(destino, f.nameWithoutExtension)
            if (f.isDirectory) f.copyRecursively(alvo, overwrite = true) else f.inputStream().use { unzip(it, alvo.path) }
        }.onFailure { Log.w(TAG, "wiiu: ${f.name}", it) }
        guardada.parentFile?.mkdirs()
        guardada.writeText(marca)
        NativeGraphicPacks.refreshGraphicPacks()
        val velhos = antes.split('\n').map { it.substringBefore('|') }.toSet()
        val novos = achados.filter { it.path !in velhos }.map { it.nameWithoutExtension.lowercase() }
        if (novos.isNotEmpty()) for (g in NativeGraphicPacks.getGraphicPackBasicInfos()) {
            val nome = NativeGraphicPacks.getGraphicPack(g.id)?.name?.lowercase() ?: continue
            if (id(chave) in g.titleIds && !g.enabled && novos.any { it == nome || g.virtualPath.lowercase().endsWith("/$it") }) NativeGraphicPacks.setGraphicPackActive(g.id, true)
        }
        return true
    }

    /** Lossless.dll da pessoa, da pasta DLL do Forja: com ela, os quadros criados podem usar o motor do Lossless Scaling */
    private fun dll() {
        val f = Dados.acha(Dados.PASTAS.dll(), "Lossless.dll", 1) ?: return
        runCatching {
            val alvo = File(NativeFrameGen.getLosslessDllPath())
            if (alvo.isFile && alvo.length() == f.length()) return
            if (NativeFrameGen.validateLosslessDll(f.path) != NativeFrameGen.LosslessDllStatus.OK) return
            alvo.parentFile?.mkdirs()
            f.copyTo(alvo, overwrite = true)
            NativeFrameGen.notifyLosslessDllChanged()
        }.onFailure { Log.w(TAG, "wiiu: dll", it) }
    }

    /** O driver de vídeo que a biblioteca mandou para este jogo. null: o do aparelho. Fica no perfil do jogo, e não no de todos, para nenhum outro o herdar */
    private fun driver(id: Long, caminho: String?) {
        try {
            val geral = if (id == 0L) caminho else null
            if (NativeSettings.getCustomDriverPath().orEmpty() != geral.orEmpty()) NativeSettings.setCustomDriverPath(geral)
            if (id == 0L) return
            val tem = NativeGameTitles.getDriverSettingForTitle(id)
            if (caminho != null) {
                if (tem.mode != DriverSettingMode.CUSTOM || tem.customPath != caminho) NativeGameTitles.setDriverSettingForTitle(id, NativeGameTitles.DriverSetting(DriverSettingMode.CUSTOM, caminho))
            } else if (tem.mode == DriverSettingMode.CUSTOM) NativeGameTitles.setDriverSettingForTitle(id, NativeGameTitles.DriverSetting(DriverSettingMode.GLOBAL))
            Log.i(TAG, "wiiu: driver ${caminho?.let { File(it).name } ?: "do aparelho"}")
        } catch (e: Exception) {
            Log.w(TAG, "wiiu: driver", e)
        }
    }

    /** O motor marca a abertura com um driver até a primeira imagem. Se a última não chegou lá, aquele jogo passa a usar o do aparelho. Devolve a chave dele */
    private fun driverQueFalhou(a: JogoWiiU, c: Context): String? {
        val titulo = listOf("custom_driver_failed", "custom_driver_pending").firstNotNullOfOrNull { n -> runCatching { File(c.dataDir, n).readLines().getOrNull(2) }.getOrNull() }
        if (runBlocking { DriverGuard.recover(c) } == null) return null
        val chave = titulo?.takeIf { it.any { x -> x != '0' && x != ' ' } }?.padStart(16, '0')?.uppercase() ?: a.chave
        Drivers.doJogo(c, Pastas.Console.WIIU, chave, Drivers.SISTEMA)
        a.avisa("Da última vez, " + (if (chave == a.chave) "este jogo" else "um jogo") + " não abriu com o driver de vídeo escolhido, e voltou para o do aparelho. Para trocar, abra Driver de vídeo nos ajustes dele")
        return chave
    }

    private val TAMANHO = Regex("""(\d{3,5})\s*[x×]\s*(\d{3,5})""")
    private val FPS = Regex("""(\d+)\s*fps""", RegexOption.IGNORE_CASE)

    /** Liga o pacote da comunidade que dá esta resolução ou estes quadros. Só mexe quando o ajuste do Forja mudou: o que a pessoa escolher nos pacotes do jogo fica */
    private fun pacote(c: Context, id: Long, que: String, v: String, qual: (List<dev.dfd.fractal.games.profile.GamePack>) -> PackSetting?) {
        val p = c.getSharedPreferences("wiiu_pacotes", Context.MODE_PRIVATE)
        val k = "$que %016x".format(id)
        if (p.getString(k, "0") == v && que == "fps" || p.getString(k, null) == v) return
        val s = runCatching { qual(loadGamePacks(id)) }.getOrNull() ?: return
        val alvo = v.toInt()
        val o: PackOption? = if (alvo == 0) null else if (que == "res") {
            val t = s.options.mapNotNull { o -> TAMANHO.find(o.label)?.let { Triple(o, it.groupValues[1].toInt(), it.groupValues[2].toInt()) } }
            val deTv = t.filter { (_, w, h) -> abs(w.toFloat() / h - 16f / 9) < 0.06f }.ifEmpty { t }
            (deTv.filter { it.third <= alvo }.maxByOrNull { it.third } ?: deTv.minByOrNull { it.third })?.first
        } else s.options.mapNotNull { o -> FPS.find(o.label)?.let { o to it.groupValues[1].toInt() } }.filter { it.second <= alvo }.maxByOrNull { it.second }?.first
        for (x in s.packIds) if (x != o?.packId && NativeGraphicPacks.getGraphicPack(x)?.isActive() == true) NativeGraphicPacks.setGraphicPackActive(x, false)
        if (o != null) {
            if (o.choice != null) NativeGraphicPacks.setGraphicPackActivePreset(o.packId, o.category, o.choice)
            NativeGraphicPacks.setGraphicPackActive(o.packId, true)
        }
        p.edit().putString(k, v).apply()
        Log.i(TAG, "wiiu: $que ${o?.label ?: "do jogo"}")
    }
}
