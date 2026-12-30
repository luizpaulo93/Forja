// SPDX-License-Identifier: GPL-3.0-or-later
package app.forja.dolphin

import android.content.Context
import android.util.Log
import app.forja.core.Pastas.Console
import app.forja.tela.Dolphin
import org.dolphinemu.dolphinemu.DolphinApplication
import org.dolphinemu.dolphinemu.features.settings.model.NativeConfig
import org.dolphinemu.dolphinemu.features.settings.model.Settings
import org.json.JSONObject
import java.io.File

/**
 * Nenhum ajuste de um jogo passa para outro. O que a pessoa muda nas telas do motor com um jogo escolhido fica num arquivo só dele, e vai para a camada que o
 * motor joga fora quando o jogo acaba. O que também existe nos ajustes do Forja vai para lá, para os dois lados dizerem a mesma coisa.
 */
object SoDoJogo {
    /** O jogo deste processo. null: os ajustes são os de todos os jogos */
    var chave: String? = null
        private set
    var console = Console.WII
        private set
    private var proprios = JSONObject()

    private val ctx: Context get() = DolphinApplication.getAppContext()
    private fun arquivo(k: String) = File(Dolphin.doJogo(ctx, k), "ajustes.json")

    fun escolhe(c: Console, jogo: String?) {
        console = c
        chave = jogo
        proprios = jogo?.let { runCatching { JSONObject(arquivo(it).readText()) }.getOrNull() } ?: JSONObject()
    }

    /** Põe no motor o que é só deste jogo. Antes do que vem dos ajustes do Forja */
    fun aplica() {
        for (k in proprios.keys()) {
            val (f, s, n) = k.split('|', limit = 3).takeIf { it.size == 3 } ?: continue
            val v = proprios.optString(k)
            runCatching { poe(NativeConfig.LAYER_CURRENT, f, s, n, v[0], v.substring(2)) }.onFailure { Log.w("Forja", "dolphin: $k", it) }
        }
    }

    private fun poe(camada: Int, f: String, s: String, k: String, tipo: Char, v: String) = when (tipo) {
        'b' -> NativeConfig.setBoolean(camada, f, s, k, v == "true")
        'i' -> NativeConfig.setInt(camada, f, s, k, v.toInt())
        'f' -> NativeConfig.setFloat(camada, f, s, k, v.toFloat())
        else -> NativeConfig.setString(camada, f, s, k, v)
    }

    private fun muda(settings: Settings, f: String, s: String, k: String, tipo: Char, v: String) {
        if (settings.writeLayer == NativeConfig.LAYER_LOCAL_GAME) { poe(NativeConfig.LAYER_LOCAL_GAME, f, s, k, tipo, v); return }
        if (Preparo.recebe(f, s, k, v)) { poe(NativeConfig.LAYER_CURRENT, f, s, k, tipo, v); return }
        val j = chave
        if (j == null) { poe(NativeConfig.LAYER_BASE, f, s, k, tipo, v); return }
        poe(NativeConfig.LAYER_CURRENT, f, s, k, tipo, v)
        proprios.put("$f|$s|$k", "$tipo:$v")
        grava(j)
    }

    private fun grava(j: String) = runCatching {
        val a = arquivo(j)
        a.parentFile?.mkdirs()
        val n = File(a.path + ".parte")
        n.writeText(proprios.toString())
        check(n.renameTo(a))
    }.onFailure { Log.w("Forja", "dolphin: ajustes do jogo", it) }

    @JvmStatic fun setBoolean(t: Settings, f: String, s: String, k: String, v: Boolean) = muda(t, f, s, k, 'b', v.toString())
    @JvmStatic fun setInt(t: Settings, f: String, s: String, k: String, v: Int) = muda(t, f, s, k, 'i', v.toString())
    @JvmStatic fun setFloat(t: Settings, f: String, s: String, k: String, v: Float) = muda(t, f, s, k, 'f', v.toString())
    @JvmStatic fun setString(t: Settings, f: String, s: String, k: String, v: String) = muda(t, f, s, k, 's', v)

    /** Volta ao que vale para todos os jogos, ou ao que vem no motor */
    @JvmStatic
    fun deleteKey(t: Settings, f: String, s: String, k: String): Boolean {
        if (t.writeLayer == NativeConfig.LAYER_LOCAL_GAME) return NativeConfig.deleteKey(NativeConfig.LAYER_LOCAL_GAME, f, s, k)
        if (Preparo.esquece(f, s, k)) return true
        val j = chave
        val tinha = NativeConfig.deleteKey(NativeConfig.LAYER_CURRENT, f, s, k)
        if (j == null) return NativeConfig.deleteKey(NativeConfig.LAYER_BASE, f, s, k) || tinha
        proprios.remove("$f|$s|$k")
        grava(j)
        return tinha
    }

    /** As telas do motor pedem para guardar */
    fun salva() {
        Controles.guarda()
        if (chave == null) NativeConfig.save(NativeConfig.LAYER_BASE)
    }
}
