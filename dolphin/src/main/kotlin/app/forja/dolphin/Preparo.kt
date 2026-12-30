// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.dolphin

import android.content.Context
import android.util.Log
import app.forja.core.Pastas
import app.forja.core.Pastas.Console
import app.forja.tela.Dolphin
import app.forja.tela.Mais
import app.forja.tela.Opcoes
import org.dolphinemu.dolphinemu.DolphinApplication
import org.dolphinemu.dolphinemu.features.settings.model.NativeConfig
import java.io.File
import kotlin.math.roundToInt

/** Leva os ajustes do Forja ao motor, sempre na camada que some quando o jogo acaba, e traz de volta o que a pessoa mudou nas telas dele */
object Preparo {
    /** Uma opção do Forja e onde ela mora no motor. leva null: o motor decide, com as correções que ele traz para cada jogo */
    private class Liga(val q: Opcoes.Opcao, val f: String, val s: String, val k: String, val tipo: Char, val leva: (String) -> String? = { it }, val traz: (String) -> String = { it })

    private val sim: (String) -> String? = { if (it == "1") "true" else "false" }
    private val simOuAuto: (String) -> String? = { if (it == "1") "true" else if (it == "0") "false" else null }
    private val zeroUm: (String) -> String = { if (it == "true") "1" else "0" }
    private fun <T> seMudou(q: Opcoes.Opcao, f: (String) -> T): (String) -> T? = { if (it == q.padrao) null else f(it) }

    private val COMUNS = listOf(
        Liga(Dolphin.PROPORCAO, "GFX", "Settings", "AspectRatio", 'i', { if (it == "larga") "1" else it }),
        Liga(Dolphin.FILTRO, "GFX", "Enhancements", "OutputResampling", 'i'),
        Liga(Dolphin.LUZ, "GFX", "Settings", "EnablePixelLighting", 'b', seMudou(Dolphin.LUZ) { sim(it)!! }, zeroUm),
        Liga(Dolphin.FILTROTEX, "GFX", "Enhancements", "ForceTextureFiltering", 'i', seMudou(Dolphin.FILTROTEX) { it }),
        Liga(Dolphin.RESOLUCAO, "GFX", "Settings", "InternalResolution", 'i'),
        Liga(Dolphin.BORDAS, "GFX", "Settings", "MSAA", 'i'),
        Liga(Dolphin.CHAO, "GFX", "Enhancements", "MaxAnisotropy", 'i'),
        Liga(Dolphin.EFEITOS, "GFX", "Settings", "ShaderCompilationMode", 'i'),
        Liga(Dolphin.VIDEO, "Dolphin", "Core", "GFXBackend", 's', { if (it == "auto") video() else it }),
        Liga(Dolphin.NUCLEOS, "Dolphin", "Core", "CPUThread", 'b', simOuAuto, zeroUm),
        Liga(Dolphin.CPU, "Dolphin", "Core", "Overclock", 'f', seMudou(Dolphin.CPU) { (it.toInt() / 100f).toString() }, { (it.toFloat() * 100).roundToInt().toString() }),
        Liga(Dolphin.SINCRONIA, "GFX", "Hardware", "VSync", 'b', sim, zeroUm),
        Liga(Dolphin.VOLUME, "Dolphin", "DSP", "Volume", 'i'),
        Liga(Dolphin.SOM, "Dolphin", "Core", "DSPHLE", 'b', simOuAuto, zeroUm),
        Liga(Dolphin.TAMANHO, "Dolphin", "Android", "ControlScale", 'i'),
        Liga(Dolphin.FORCA, "Dolphin", "Android", "ControlOpacity", 'i'),
        Liga(Dolphin.TRAPACAS, "Dolphin", "Core", "EnableCheats", 'b', sim, zeroUm),
        Liga(Dolphin.MEDIDOR, "GFX", "Settings", "ShowFPS", 'b', sim, zeroUm),
    )
    private val DO_GC = listOf(Liga(Dolphin.IDIOMA_GC, "Dolphin", "Core", "SelectedLanguage", 'i'))
    private val DO_WII = listOf(
        Liga(Dolphin.IDIOMA_WII, "SYSCONF", "IPL", "LNG", 'i'),
        Liga(Dolphin.PONTEIRO, "Dolphin", "Android", "IRMode", 'i', { if (it == "giro") "0" else it }),
    )
    private fun ligas() = COMUNS + if (SoDoJogo.console == Console.WII) DO_WII else DO_GC

    val mais: Mais get() = if (SoDoJogo.console == Console.WII) Dolphin.WII else Dolphin.GAMECUBE
    private val ctx: Context get() = DolphinApplication.getAppContext()
    fun valor(q: Opcoes.Opcao): String = mais.valor(ctx, SoDoJogo.chave, q)
    fun muda(q: Opcoes.Opcao, v: String) = mais.muda(ctx, SoDoJogo.chave, q, v)

    /** O Vulkan onde ele existe de verdade. Num aparelho sem ele, ou num celular virtual, o OpenGL */
    private fun video(): String {
        val p = ctx.packageManager
        return if (p.hasSystemFeature(android.content.pm.PackageManager.FEATURE_VULKAN_HARDWARE_VERSION, 0x401000)) "Vulkan" else "OGL"
    }

    @Synchronized
    fun leva() {
        SoDoJogo.aplica()
        for (l in ligas()) try {
            val v = l.leva(valor(l.q))
            val agora = NativeConfig.LAYER_CURRENT
            if (v == null) { NativeConfig.deleteKey(agora, l.f, l.s, l.k); continue }
            when (l.tipo) {
                'b' -> NativeConfig.setBoolean(agora, l.f, l.s, l.k, v == "true")
                'i' -> NativeConfig.setInt(agora, l.f, l.s, l.k, v.toInt())
                'f' -> NativeConfig.setFloat(agora, l.f, l.s, l.k, v.toFloat())
                else -> NativeConfig.setString(agora, l.f, l.s, l.k, v)
            }
        } catch (e: Exception) {
            Log.w("Forja", "dolphin: ${l.q.chave}", e)
        }
        fun liga(f: String, s: String, k: String, v: Boolean?) { if (v == null) NativeConfig.deleteKey(NativeConfig.LAYER_CURRENT, f, s, k) else NativeConfig.setBoolean(NativeConfig.LAYER_CURRENT, f, s, k, v) }
        liga("GFX", "Settings", "wideScreenHack", if (valor(Dolphin.PROPORCAO) == "larga") true else null)
        liga("Dolphin", "Core", "OverclockEnable", if (valor(Dolphin.CPU) != "100") true else null)
        liga("GFX", "Settings", "ShowSpeed", valor(Dolphin.MEDIDOR) == "1")
        // Num Android de computador, um tradutor roda o código ARM, e ele não aceita que o motor use falhas de memória como atalho
        if (android.os.Build.SUPPORTED_ABIS[0] != "arm64-v8a") for (k in listOf("Fastmem", "PageTableFastmem", "FastmemArena", "LargeEntryPointsMap")) liga("Dolphin", "Core", k, false)
        runCatching { NativeConfig.setString(NativeConfig.LAYER_CURRENT, "GFX", "Settings", "DriverLibName", biblioteca) }.onFailure { Log.w("Forja", "dolphin: driver", it) }
        val pacote = pasta?.let { File(it, Pastas.TEXTURAS) }
        liga("GFX", "Settings", "HiresTextures", when (valor(Dolphin.TEXTURAS)) { "1" -> true; "0" -> false; else -> if (tem(pacote, 0)) true else null })
    }

    /** A pasta do jogo aberto */
    var pasta: File? = null

    // ---- O driver de vídeo que a biblioteca mandou. O motor o procura numa pasta com nome fixo: ela é só um atalho para a cópia que todos os consoles usam ----

    private var biblioteca = ""

    /** Antes de o motor ligar. caminho vazio: o do aparelho */
    fun driver(c: Context, caminho: String?) {
        biblioteca = ""
        val aqui = File(c.filesDir, "dolphin-drivers/Extracted")
        try {
            // um atalho sai sem levar junto o driver para onde ele aponta
            if (java.nio.file.Files.isSymbolicLink(aqui.toPath())) aqui.delete()
            val d = caminho?.takeIf { it.isNotEmpty() }?.let(::File)
            val lib = d?.let { org.json.JSONObject(File(it, "meta.json").readText()).optString("libraryName") }?.takeIf { it.isNotEmpty() && File(d, it).isFile }
            if (d == null || lib == null) { aqui.mkdirs(); return }
            aqui.deleteRecursively()
            android.system.Os.symlink(d.path, aqui.path)
            biblioteca = lib
            Log.i("Forja", "dolphin: driver ${d.name}")
        } catch (e: Exception) {
            Log.w("Forja", "dolphin: driver", e)
            aqui.mkdirs()
        }
    }

    private fun tem(d: File?, fundo: Int): Boolean = d?.listFiles()?.any { !it.name.startsWith(".") && (it.isFile && it.extension.lowercase() in setOf("png", "dds") || it.isDirectory && fundo < 4 && tem(it, fundo + 1)) } == true

    /** A pessoa mudou este ajuste numa tela do motor. true: ele também é do Forja, e já está guardado */
    fun recebe(f: String, s: String, k: String, v: String): Boolean {
        val l = ligas().firstOrNull { it.f == f && it.s == s && it.k == k } ?: return k == "OverclockEnable" && f == "Dolphin" && v == "true"
        val x = l.traz(v)
        val y = if (x in l.q.valores) x else x.toDoubleOrNull()?.let { n -> l.q.valores.filter { it.toDoubleOrNull() != null }.minByOrNull { kotlin.math.abs(it.toDouble() - n) } } ?: return false
        if (valor(l.q) != y) muda(l.q, y)
        return true
    }

    fun esquece(f: String, s: String, k: String): Boolean {
        val l = ligas().firstOrNull { it.f == f && it.s == s && it.k == k } ?: return false
        mais.opcoes(ctx).escreve(SoDoJogo.chave, l.q.chave, null)
        leva()
        return true
    }

    /** O save do GameCube fica na pasta do jogo. O do Wii, na memória do console */
    fun saves(d: File) {
        val s = File(d, Pastas.SAVES).apply { mkdirs() }
        NativeConfig.setInt(NativeConfig.LAYER_CURRENT, "Dolphin", "Core", "SlotA", 8)
        NativeConfig.setString(NativeConfig.LAYER_CURRENT, "Dolphin", "Core", "GCIFolderAPathOverride", s.path)
    }
}
